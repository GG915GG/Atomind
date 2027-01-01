package com.atomind.chat.data.sandbox

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import com.atomind.chat.data.net.Net
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.tukaani.xz.XZInputStream

/**
 * A private Linux userspace for the model's bash tool.
 *
 * The app ships a compressed Alpine rootfs (bash + Python 3, aarch64) and a Termux PRoot binary.
 * PRoot only fakes root/chroot inside this rootfs; the host process stays the app's own UID and
 * cannot read other apps' data or touch the host filesystem outside what we bind (dev/proc/sys/tmp).
 */
object LinuxSandbox {

    data class Result(
        val exitCode: Int,
        val output: String,
        val timedOut: Boolean
    )

    private const val ASSET_ROOTFS = "linux-rootfs.tar.xz"
    private const val ROOTFS_VERSION = "2"
    private const val TMP_ARCHIVE = "rootfs.tar.xz.tmp"
    private const val STAGING_DIR = "rootfs.installing"
    private const val MAX_OUTPUT = 48 * 1024
    const val SESSION_TTL_MS: Long = 3L * 24 * 60 * 60 * 1000L
    const val GUEST_WORKSPACE = "/workspace"
    const val GUEST_UPLOADS = "/workspace/uploads"
    private const val META_CREATED_AT = ".created_at"

    /** Lifecycle state of the installed rootfs, shown on the sandbox settings page. */
    enum class Status { READY, NOT_INSTALLED, DISABLED, DOWNLOADING, ERROR }

    @Volatile private var ready = false
    /** Policy mirrored from AppSettings.sandboxEnabled; false blocks every entry point. */
    @Volatile private var enabled = true
    /** Policy mirrored from AppSettings.sandboxDeleted; true never auto-extracts again. */
    @Volatile private var deleted = false
    /** Policy mirrored from AppSettings.sandboxIsolateSessions; true keeps /workspace per chat. */
    @Volatile private var isolateSessions = true
    /** True while a download / extraction / deletion is in flight. */
    @Volatile private var busy = false
    /** Last install/download failure, cleared on the next success. */
    @Volatile private var lastError: String? = null
    private val lock = Any()

    private fun baseDir(context: Context): File = File(context.filesDir, "linux")
    private fun rootfsDir(context: Context): File = File(baseDir(context), "rootfs")
    private fun marker(context: Context): File = File(baseDir(context), "rootfs.ready")
    private fun prootTmpDir(context: Context): File = File(baseDir(context), "tmp").apply { mkdirs() }
    private fun sessionsRoot(context: Context): File = File(baseDir(context), "sessions").apply { mkdirs() }

    private fun sanitizeSessionId(conversationId: String): String {
        val cleaned = conversationId.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
        return cleaned.ifBlank { "default" }
    }

    fun sessionDir(context: Context, conversationId: String): File =
        File(
            sessionsRoot(context),
            if (isolateSessions) sanitizeSessionId(conversationId) else "shared"
        )

    fun sessionWorkspaceDir(context: Context, conversationId: String, createdAt: Long = 0L): File {
        val session = sessionDir(context, conversationId).apply { mkdirs() }
        val meta = File(session, META_CREATED_AT)
        if (!meta.exists()) {
            val ts = if (createdAt > 0L) createdAt else System.currentTimeMillis()
            runCatching { meta.writeText(ts.toString()) }
        }
        return File(session, "workspace").apply { mkdirs() }
    }

    fun sessionTmpDir(context: Context, conversationId: String, createdAt: Long = 0L): File {
        sessionWorkspaceDir(context, conversationId, createdAt)
        return File(sessionDir(context, conversationId), "tmp").apply { mkdirs() }
    }

    /** Deletes one conversation's private workspace/tmp without touching shared rootfs or pip packages. */
    fun deleteSession(context: Context, conversationId: String) {
        if (conversationId.isBlank()) return
        runCatching { sessionDir(context, conversationId).deleteRecursively() }
    }

    /**
     * Deletes every conversation sandbox directory older than [ttlMs] (default 3 days from session
     * creation). The shared Alpine rootfs and all pip-installed packages remain untouched.
     */
    fun cleanupExpiredSessions(context: Context, ttlMs: Long = SESSION_TTL_MS): Int {
        val now = System.currentTimeMillis()
        val root = sessionsRoot(context)
        val children = root.listFiles() ?: return 0
        var removed = 0
        for (dir in children) {
            if (!dir.isDirectory) continue
            val meta = File(dir, META_CREATED_AT)
            val createdAt = runCatching { meta.takeIf { it.exists() }?.readText()?.trim()?.toLong() }.getOrNull()
                ?: dir.lastModified()
            if (createdAt > 0L && now - createdAt >= ttlMs) {
                if (runCatching { dir.deleteRecursively() }.getOrDefault(false)) removed++
            }
        }
        return removed
    }

    /**
     * Copies an app-private attachment file into this conversation's isolated `/workspace/uploads/`
     * directory and returns the guest path (e.g. `/workspace/uploads/report.xlsx`), or null on failure.
     */
    suspend fun stageAttachment(
        context: Context,
        conversationId: String,
        createdAt: Long,
        sourcePath: String,
        displayName: String
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(sourcePath)
            if (!src.exists() || !src.isFile || !src.canRead()) return@runCatching null
            val workspace = sessionWorkspaceDir(context, conversationId, createdAt)
            val uploads = File(workspace, "uploads").apply { mkdirs() }
            val safeName = sanitizeFileName(displayName.ifBlank { src.name })
            var target = File(uploads, safeName)
            // Avoid colliding with another file that has the same name but different content/size.
            if (target.exists() && target.length() != src.length()) {
                val dot = safeName.lastIndexOf('.')
                val stem = if (dot > 0) safeName.substring(0, dot) else safeName
                val ext = if (dot > 0) safeName.substring(dot) else ""
                var idx = 1
                while (target.exists() && target.length() != src.length()) {
                    target = File(uploads, "${stem}_${idx++}$ext")
                }
            }
            if (!target.exists()) {
                FileInputStream(src).use { input ->
                    FileOutputStream(target).use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
            }
            "$GUEST_UPLOADS/${target.name}"
        }.getOrNull()
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
            .replace(Regex("[\\u0000-\\u001F/:*?\"<>|]"), "_")
            .trimStart('.')
            .take(120)
        return base.ifBlank { "file" }
    }

    private fun nativeDir(context: Context): File = File(context.applicationInfo.nativeLibraryDir)
    private fun proot(context: Context): File = File(nativeDir(context), "libproot.so")
    private fun loader(context: Context): File = File(nativeDir(context), "libproot-loader.so")

    private fun usable(context: Context): Boolean {
        val root = rootfsDir(context)
        val version = marker(context).takeIf { it.exists() }?.let {
            runCatching { it.readText().trim() }.getOrNull()
        }
        return version == ROOTFS_VERSION &&
            File(root, "usr/bin/python3").exists() &&
            File(root, "usr/bin/pip3").exists()
    }

    /** Mirrors AppSettings.sandboxEnabled / sandboxDeleted into the sandbox process state. */
    fun applyPolicy(enabled: Boolean, deleted: Boolean) {
        this.enabled = enabled
        this.deleted = deleted
    }

    fun applySessionIsolation(isolate: Boolean) {
        this.isolateSessions = isolate
    }

    /** True when the APK still bundles the compressed Alpine rootfs asset. */
    fun hasBundledAsset(context: Context): Boolean =
        runCatching { context.assets.open(ASSET_ROOTFS).use { true } }.getOrDefault(false)

    /** Recursively sums the bytes of filesDir/linux/rootfs (symlinks are not followed). */
    fun installedBytes(context: Context): Long {
        val root = rootfsDir(context)
        if (!root.exists()) return 0L
        var total = 0L
        fun walk(dir: File) {
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (Files.isSymbolicLink(child.toPath())) continue
                if (child.isDirectory) walk(child) else if (child.isFile) total += child.length()
            }
        }
        runCatching { walk(root) }
        return total
    }

    /**
     * Current lifecycle state. [enabled]/[deleted] come from the persisted settings so this
     * object never guesses the user's policy.
     */
    fun status(context: Context, enabled: Boolean, deleted: Boolean): Status = when {
        busy -> Status.DOWNLOADING
        !enabled -> Status.DISABLED
        usable(context) -> Status.READY
        lastError != null -> Status.ERROR
        deleted -> Status.NOT_INSTALLED
        else -> Status.NOT_INSTALLED
    }

    /** Removes the installed rootfs + marker. Keeps sessions unless [clearSessions] is true. */
    fun deleteRootfs(context: Context, clearSessions: Boolean = false) {
        synchronized(lock) {
            if (busy) return
            busy = true
            try {
                val base = baseDir(context)
                runCatching { rootfsDir(context).deleteRecursively() }
                runCatching { File(base, STAGING_DIR).deleteRecursively() }
                runCatching { File(base, "rootfs-root-backup").deleteRecursively() }
                runCatching { File(base, TMP_ARCHIVE).delete() }
                runCatching { marker(context).delete() }
                if (clearSessions) runCatching { File(base, "sessions").deleteRecursively() }
                ready = false
                deleted = true
                lastError = null
                android.util.Log.d("LinuxSandbox", "rootfs deleted")
            } finally {
                busy = false
            }
        }
    }

    /** Drops every per-conversation workspace without touching the shared rootfs. */
    fun clearSessions(context: Context) {
        runCatching { File(baseDir(context), "sessions").deleteRecursively() }
    }

    /** Restores the sandbox from the APK-bundled asset (explicit user action). */
    fun installFromAsset(context: Context): kotlin.Result<Unit> {
        synchronized(lock) {
            if (busy) return kotlin.Result.failure(IllegalStateException("Another sandbox operation is running"))
            busy = true
            lastError = null
        }
        try {
            return synchronized(lock) {
                val asset = context.assets.open(ASSET_ROOTFS)
                installArchiveLocked(context, asset, null)
            }
        } catch (e: Exception) {
            lastError = e.message ?: e.javaClass.simpleName
            return kotlin.Result.failure(e)
        } finally {
            synchronized(lock) { busy = false }
        }
    }

    /**
     * Downloads linux-rootfs.tar.xz from [url] into filesDir/linux/rootfs.tar.xz.tmp, then swaps it
     * in with the same hardened extraction used for the bundled asset. Reports 0..100 progress.
     * The temp archive is always removed on failure; cancellation propagates to the caller.
     */
    suspend fun installFromRemote(
        context: Context,
        url: String,
        onProgress: (Int) -> Unit
    ): kotlin.Result<Unit> = withContext(Dispatchers.IO) {
        val target = url.trim()
        if (target.isEmpty()) {
            return@withContext kotlin.Result.failure(IllegalArgumentException("下载地址为空"))
        }
        if (!target.startsWith("http://", true) && !target.startsWith("https://", true)) {
            return@withContext kotlin.Result.failure(IllegalArgumentException("下载地址必须以 http:// 或 https:// 开头"))
        }
        val job = currentCoroutineContext()[kotlinx.coroutines.Job]
        synchronized(lock) {
            if (busy) return@withContext kotlin.Result.failure(IllegalStateException("已有沙盒任务在进行中"))
            busy = true
            lastError = null
        }
        val base = baseDir(context).apply { mkdirs() }
        val tmp = File(base, TMP_ARCHIVE)
        try {
            onProgress(0)
            runCatching { tmp.delete() }
            val client = Net.client.newBuilder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()
            val request = Request.Builder()
                .url(target)
                .header("User-Agent", "Atomind-Android")
                .build()
            val httpCall = client.newCall(request)
            val handle = job?.invokeOnCompletion { httpCall.cancel() }
            try {
                if (job != null && !job.isActive) {
                    throw CancellationException("沙盒下载已取消")
                }
                httpCall.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw java.io.IOException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw java.io.IOException("下载响应为空")
                    val total = body.contentLength()
                    var written = 0L
                    var lastPct = -1
                    body.byteStream().use { input ->
                        FileOutputStream(tmp).use { out ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (job != null && !job.isActive) {
                                    throw CancellationException("沙盒下载已取消")
                                }
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                written += n
                                if (total > 0L) {
                                    val pct = ((written * 80L) / total).toInt().coerceIn(0, 80)
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        onProgress(pct)
                                    }
                                }
                            }
                        }
                    }
                }
            } finally {
                handle?.dispose()
            }
            if (!tmp.exists() || tmp.length() <= 0L) {
                throw java.io.IOException("下载的 rootfs 归档为空")
            }
            onProgress(82)
            val result = synchronized(lock) {
                installArchiveLocked(
                    context,
                    FileInputStream(tmp),
                    { p -> onProgress(82 + (p * 18) / 100) }
                )
            }
            runCatching { tmp.delete() }
            result
        } catch (cancel: CancellationException) {
            runCatching { tmp.delete() }
            throw cancel
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            lastError = e.message ?: e.javaClass.simpleName
            kotlin.Result.failure(e)
        } finally {
            synchronized(lock) { busy = false }
        }
    }

    /**
     * Extracts [input] into a staging dir, verifies python3/pip3, then swaps it in as rootfs and
     * writes the version marker. Caller must hold [lock] and have set [busy]. Preserves /root.
     */
    private fun installArchiveLocked(
        context: Context,
        input: InputStream,
        onProgress: ((Int) -> Unit)?
    ): kotlin.Result<Unit> {
        val base = baseDir(context).apply { mkdirs() }
        val root = rootfsDir(context)
        val staging = File(base, STAGING_DIR)
        val backup = File(base, "rootfs-root-backup")
        return try {
            // Keep the sandbox's persistent /root across an upgrade/reinstall.
            val userHome = File(root, "root")
            if (!backup.exists() && userHome.exists()) {
                if (!userHome.renameTo(backup)) {
                    userHome.copyRecursively(backup, overwrite = true)
                    userHome.deleteRecursively()
                }
            }
            if (staging.exists()) staging.deleteRecursively()
            staging.mkdirs()
            onProgress?.invoke(0)
            extractRootfs(input, staging)
            if (!File(staging, "usr/bin/python3").exists() || !File(staging, "usr/bin/pip3").exists()) {
                throw IllegalStateException("rootfs 归档缺少 python3/pip3，无法作为沙盒使用")
            }
            onProgress?.invoke(95)
            if (root.exists()) root.deleteRecursively()
            if (!staging.renameTo(root)) {
                staging.copyRecursively(root, overwrite = true)
                staging.deleteRecursively()
            }
            if (backup.exists()) {
                val freshHome = File(root, "root").apply { mkdirs() }
                backup.listFiles()?.forEach { child ->
                    val dst = File(freshHome, child.name)
                    runCatching {
                        if (dst.exists()) dst.deleteRecursively()
                        if (!child.renameTo(dst)) {
                            child.copyRecursively(dst, overwrite = true)
                            child.deleteRecursively()
                        }
                    }.onFailure {
                        android.util.Log.w("LinuxSandbox", "could not restore ${child.name}", it)
                    }
                }
                if (backup.listFiles().isNullOrEmpty()) backup.delete()
            }
            marker(context).writeText(ROOTFS_VERSION)
            configureNetwork(context, root)
            File(root, "workspace").mkdirs()
            ready = true
            deleted = false
            lastError = null
            onProgress?.invoke(100)
            android.util.Log.d("LinuxSandbox", "rootfs v$ROOTFS_VERSION installed at ${root.absolutePath}")
            kotlin.Result.success(Unit)
        } catch (e: Exception) {
            runCatching { staging.deleteRecursively() }
            lastError = e.message ?: e.javaClass.simpleName
            kotlin.Result.failure(e)
        } finally {
            runCatching { input.close() }
        }
    }

    /**
     * Loads the rootfs from APK assets when the sandbox is enabled and has not been deleted.
     * Never re-extracts after the user deleted the rootfs; explicit restore goes through
     * [installFromAsset] / [installFromRemote].
     */
    suspend fun ensureReady(context: Context) {
        if (!enabled || deleted) return
        if (ready && usable(context)) return
        if (busy) return
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                if (!enabled || deleted) return@synchronized
                if (ready && usable(context)) return@synchronized
                if (busy) return@synchronized
                busy = true
                try {
                    if (!usable(context)) {
                        val asset = runCatching { context.assets.open(ASSET_ROOTFS) }.getOrNull()
                        if (asset == null) {
                            lastError = "内置 rootfs 资源缺失，请从仓库下载恢复"
                            android.util.Log.w("LinuxSandbox", "bundled asset $ASSET_ROOTFS missing")
                            return@synchronized
                        }
                        val res = installArchiveLocked(context, asset, null)
                        if (res.isFailure) {
                            android.util.Log.w("LinuxSandbox", "rootfs install failed", res.exceptionOrNull())
                            return@synchronized
                        }
                    }
                    val root = rootfsDir(context)
                    configureNetwork(context, root)
                    // Mount point for per-conversation isolated workspaces (created once in shared rootfs).
                    File(root, "workspace").mkdirs()
                    cleanupExpiredSessions(context)
                    ready = true
                    android.util.Log.d("LinuxSandbox", "rootfs v$ROOTFS_VERSION ready at ${root.absolutePath}")
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    lastError = e.message ?: e.javaClass.simpleName
                    android.util.Log.w("LinuxSandbox", "prewarm failed", e)
                } finally {
                    busy = false
                }
            }
        }
    }

    /**
     * PRoot shares Android's network stack, so the guest only lacks resolver configuration.
     * Refresh it before every command: switching Wi-Fi/VPN changes the host's DNS servers.
     */
    private fun configureNetwork(context: Context, root: File) {
        val servers = LinkedHashSet<String>()
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val lp: LinkProperties? = cm?.activeNetwork?.let { cm.getLinkProperties(it) }
            lp?.dnsServers?.forEach { address ->
                val text = address.hostAddress?.substringBefore('%').orEmpty()
                if (text.isNotBlank() && (text.contains(':') || Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(text))) {
                    servers += text
                }
            }
        }.onFailure { android.util.Log.w("LinuxSandbox", "DNS lookup failed", it) }
        // Public resolvers keep pip usable when Android reports an unusable VPN/tunnel DNS.
        servers += listOf("223.5.5.5", "119.29.29.29")
        val etc = File(root, "etc").apply { mkdirs() }
        writeRegularFile(
            File(etc, "resolv.conf"),
            buildString {
                appendLine("# Managed by PrismChat from the phone's active network")
                servers.forEach { appendLine("nameserver $it") }
                appendLine("options timeout:2 attempts:3")
            }
        )
        val hosts = File(etc, "hosts")
        if (!hosts.exists() || hosts.length() == 0L) {
            writeRegularFile(
                hosts,
                "127.0.0.1 localhost localhost.localdomain\n" +
                    "::1 localhost ip6-localhost ip6-loopback\n"
            )
        }
    }

    private fun writeRegularFile(file: File, text: String) {
        file.parentFile?.mkdirs()
        if (Files.isSymbolicLink(file.toPath()) || file.isDirectory) file.deleteRecursively()
        file.writeText(text)
    }

    /**
     * Hardened tar.xz extraction shared by the bundled asset and the remote download.
     * [input] is an XZ-compressed tar stream; entries that escape [root] are rejected.
     */
    private fun extractRootfs(input: InputStream, root: File) {
        XZInputStream(input).use { xz ->
            TarArchiveInputStream(xz).use { tar ->
                var entry: TarArchiveEntry? = tar.nextEntry
                while (entry != null) {
                    val name = entry.name.removePrefix("./").trimEnd('/')
                    if (name.isNotEmpty() && name != ".") {
                        val target = File(root, name)
                        val canonicalRoot = root.canonicalFile
                        if (target.canonicalFile.path != canonicalRoot.path &&
                            !target.canonicalFile.path.startsWith(canonicalRoot.path + File.separator)
                        ) {
                            throw IllegalStateException("Unsafe rootfs entry: $name")
                        }
                        when {
                            entry.isDirectory -> target.mkdirs()
                            entry.isSymbolicLink -> {
                                target.parentFile?.mkdirs()
                                runCatching { target.delete() }
                                val link = entry.linkName
                                runCatching { Files.createSymbolicLink(target.toPath(), Paths.get(link)) }
                            }
                            entry.isLink -> {
                                target.parentFile?.mkdirs()
                                runCatching { target.delete() }
                                val linkTarget = File(root, entry.linkName)
                                if (linkTarget.exists()) {
                                    runCatching {
                                        Files.copy(
                                            linkTarget.toPath(), target.toPath(),
                                            StandardCopyOption.REPLACE_EXISTING
                                        )
                                    }
                                }
                            }
                            else -> {
                                target.parentFile?.mkdirs()
                                target.outputStream().use { out -> tar.copyTo(out) }
                                val mode = entry.mode
                                if (mode and 0b001_000_000 != 0) target.setExecutable(true, false)
                                if (mode and 0b100_000_000 != 0) target.setReadable(true, false)
                                if (mode and 0b010_000_000 != 0) target.setWritable(true, false)
                            }
                        }
                    }
                    entry = tar.nextEntry
                }
            }
        }
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    /** Runs [command] inside the Linux guest. Output is bounded so it is safe to send back to the model. */
    suspend fun run(
        context: Context,
        command: String,
        conversationId: String? = null,
        conversationCreatedAt: Long = 0L,
        timeoutMs: Long = 120_000
    ): Result =
        withContext(Dispatchers.IO) {
            if (!enabled) {
                return@withContext Result(
                    127,
                    "Linux 沙盒当前已禁用。用户可在 设置 → Linux 沙盒 中重新启用。",
                    false
                )
            }
            if (deleted) {
                return@withContext Result(
                    127,
                    "Linux 沙盒环境已删除。用户可在 设置 → Linux 沙盒 中从仓库或内置包恢复。",
                    false
                )
            }
            ensureReady(context)
            if (!usable(context)) {
                val why = lastError ?: "rootfs 尚未安装"
                return@withContext Result(
                    127,
                    "Linux 沙盒不可用：$why。用户可在 设置 → Linux 沙盒 中下载或恢复。",
                    false
                )
            }
            val root = rootfsDir(context)
            configureNetwork(context, root)
            val native = nativeDir(context)
            val prootTmp = prootTmpDir(context)
            val sessionId = conversationId?.takeIf { it.isNotBlank() }
            val workspace = sessionId?.let { sessionWorkspaceDir(context, it, conversationCreatedAt) }
            val tmp = sessionId?.let { sessionTmpDir(context, it, conversationCreatedAt) } ?: prootTmp
            if (workspace != null) File(root, "workspace").mkdirs()
            val p = proot(context)
            val l = loader(context)
            if (!p.exists() || !l.exists()) {
                return@withContext Result(127, "proot runtime is missing from the APK", false)
            }
            val args = mutableListOf(
                p.absolutePath,
                "--link2symlink",
                "-0",
                "-r", root.absolutePath,
                "-b", "/dev",
                "-b", "/proc",
                "-b", "/sys",
                "-b", "${tmp.absolutePath}:/tmp"
            )
            if (workspace != null) {
                args += "-b"
                args += "${workspace.absolutePath}:$GUEST_WORKSPACE"
                args += "-w"
                args += GUEST_WORKSPACE
            } else {
                args += "-w"
                args += "/root"
            }
            args += listOf(
                "/usr/bin/env", "-i",
                "HOME=/root",
                "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                "TERM=xterm",
                "LANG=C.UTF-8",
                "SSL_CERT_FILE=/etc/ssl/certs/ca-certificates.crt",
                "SSL_CERT_DIR=/etc/ssl/certs",
                "bash", "-lc", command
            )
            val process = ProcessBuilder(args).apply {
                directory(baseDir(context))
                environment()["PROOT_LOADER"] = l.absolutePath
                environment()["PROOT_TMP_DIR"] = prootTmp.absolutePath
                environment()["PROOT_NO_SECCOMP"] = "1"
                environment()["LD_LIBRARY_PATH"] = native.absolutePath
                environment()["PROOT_VERBOSE"] = ""
                redirectErrorStream(true)
            }.start()
            android.util.Log.d("LinuxSandbox", "run: ${command.take(120)}")
            val output = StringBuilder()
            val reader = Thread {
                runCatching {
                    process.inputStream.bufferedReader().useLines { lines ->
                        for (line in lines) {
                            synchronized(output) {
                                if (output.length < MAX_OUTPUT) output.append(line).append('\n')
                            }
                        }
                    }
                }
            }.apply { isDaemon = true; start() }
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
            }
            runCatching { reader.join(1500) }
            if (!finished) {
                return@withContext Result(124, "Command timed out after ${timeoutMs / 1000}s.\n" + output.toString(), true)
            }
            val text = synchronized(output) { output.toString() }
            android.util.Log.d("LinuxSandbox", "exit=${process.exitValue()} bytes=${text.length}")
            Result(process.exitValue(), text, false)
        }
}

/** Appends a tool result with stdout/stderr and a clear exit status for the model. */
fun LinuxSandbox.Result.asToolText(): String {
    val head = buildString {
        if (timedOut) append("TIMEOUT\n")
        append("exit_code=").append(exitCode).append('\n')
    }
    val trimmed = output.trimEnd()
    return when {
        trimmed.isBlank() -> head + "(no output)"
        trimmed.length > 48 * 1024 -> head + trimmed.take(48 * 1024) + "\n… (truncated)"
        else -> head + trimmed
    }
}
