package com.atomind.chat.data.files

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.MediaTypes
import com.atomind.chat.data.provider.ToolSpec
import com.atomind.chat.data.sandbox.LinuxSandbox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID

/** Outcome of one `submit` tool call. [attachment] is set whenever the app-private copy succeeded. */
data class SubmissionResult(
    val attachment: Attachment?,
    val description: String?,
    val error: String?,
    /** Concise text returned to the model as the tool message. */
    val toolText: String
)

/**
 * Model-facing `submit` tool backend.
 *
 * The model writes a file inside the Linux sandbox (`/root/report.xlsx`, `/tmp/plot.png`, …) and
 * then calls `submit` with that path. We stream a copy into the app's private attachments dir
 * (where the chat UI can always read it) and export a second copy to the public Download folder
 * so the user can also find it from Files / Downloads.
 */
object FileSubmission {
    const val TOOL_NAME = "submit"
    const val MAX_FILE_BYTES: Long = 64L * 1024 * 1024
    private const val COPY_BUFFER = 64 * 1024

    /** OpenAI-style function schema. Only `path` is required; `description` is an optional caption. */
    val TOOL_SPEC: ToolSpec = ToolSpec(
        name = TOOL_NAME,
        description = "把你在 Linux 沙盒里生成好的任意文件交付给用户（Excel、Word、PPT、PDF、图片、音频、视频、压缩包、代码等）。" +
            "每生成一个文件就调用一次 submit，path 填文件在沙盒内的路径（例如 /root/report.xlsx）。" +
            "提交后用户会在你的回复下方看到该文件的卡片，同时文件会自动保存到手机的 Download 文件夹；" +
            "在回复里用文件名引用它即可，不需要再输出文件内容或 base64。",
        parametersJson = """{"type":"object","properties":{"path":{"type":"string","description":"要交付的文件在 Linux 沙盒中的路径，例如 /root/report.xlsx 或 /tmp/chart.png"},"description":{"type":"string","description":"可选：给文件卡片的一句简短说明"}},"required":["path"]}"""
    )

    /**
     * Resolves a guest path to the host file inside the sandbox.
     *
     * - `/root/x` -> `filesDir/linux/rootfs/root/x`
     * - `/tmp/x`  -> `filesDir/linux/tmp/x` (LinuxSandbox binds that dir to /tmp)
     * - relative  -> under `/root`
     * - other absolute paths under `/home`, `/usr`, `/etc`, … -> inside the canonical rootfs
     *
     * Returns null when the path is empty, escapes the sandbox via `..` or a symlink, or resolves
     * outside the rootfs. Never leaks host paths to the caller.
     */
    fun resolve(context: Context, path: String, conversationId: String? = null): File? {
        val raw = path.trim()
        if (raw.isEmpty() || raw.indexOf('\u0000') >= 0) return null
        // Backslashes are not valid guest separators; normalise them so a Windows-style path
        // cannot smuggle anything odd past the checks.
        val normalized = raw.replace('\\', '/')
        val rootfs = runCatching { File(context.filesDir, "linux/rootfs").canonicalFile }.getOrNull()
            ?: return null
        val sessionId = conversationId?.takeIf { it.isNotBlank() }
        val workspace = sessionId?.let {
            runCatching { LinuxSandbox.sessionWorkspaceDir(context, it).canonicalFile }.getOrNull()
        }
        val tmp = runCatching {
            if (sessionId != null) LinuxSandbox.sessionTmpDir(context, sessionId).canonicalFile
            else File(context.filesDir, "linux/tmp").canonicalFile
        }.getOrNull() ?: return null
        // Resolve the guest path lexically like Linux would: relative paths start at /workspace
        // when scoped to a conversation (else /root), and `..` may never climb above the root.
        val segments = java.util.ArrayDeque<String>()
        if (!normalized.startsWith("/")) segments.add(if (workspace != null) "workspace" else "root")
        for (part in normalized.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> {
                    if (segments.isEmpty()) return null
                    segments.removeLast()
                }
                else -> segments.add(part)
            }
        }
        val guest = "/" + segments.joinToString("/")
        val candidate: File = when {
            workspace != null && (guest == "/workspace" || guest.startsWith("/workspace/")) ->
                File(workspace, guest.removePrefix("/workspace").trimStart('/'))
            guest == "/tmp" || guest.startsWith("/tmp/") ->
                File(tmp, guest.removePrefix("/tmp").trimStart('/'))
            else ->
                File(rootfs, guest.trimStart('/'))
        }
        val canonical = try {
            candidate.canonicalFile
        } catch (_: Exception) {
            return null
        }
        return when {
            workspace != null && isWithin(canonical, workspace) -> canonical
            isWithin(canonical, tmp) -> canonical
            isWithin(canonical, rootfs) -> canonical
            else -> null
        }
    }

    private fun isWithin(file: File, dir: File): Boolean {
        val d = dir.canonicalPath
        val f = file.canonicalPath
        return f == d || f.startsWith(d + File.separator)
    }

    /**
     * Runs the submit tool. Always returns a result; never throws (except coroutine cancellation).
     * [description] is accepted for forward compatibility but not persisted: [Attachment] has no
     * caption field and the card shows `EXT · size` like DSH.
     */
    suspend fun submit(
        context: Context,
        path: String,
        description: String? = null,
        conversationId: String? = null
    ): SubmissionResult = withContext(Dispatchers.IO) {
        val caption = description?.trim()?.takeIf { it.isNotEmpty() }
        try {
            val source = resolve(context, path, conversationId)
                ?: return@withContext failure("无法提交：路径无效或越出了沙盒范围（$path）", caption)
            if (!source.exists()) {
                return@withContext failure("无法提交：沙盒中不存在文件 $path", caption)
            }
            if (source.isDirectory) {
                return@withContext failure("无法提交：$path 是目录，不是文件", caption)
            }
            if (!source.canRead()) {
                return@withContext failure("无法提交：没有读取 $path 的权限", caption)
            }
            val size = source.length()
            if (size > MAX_FILE_BYTES) {
                return@withContext failure(
                    "无法提交：文件过大（${humanSize(size)}），单个文件上限为 ${humanSize(MAX_FILE_BYTES)}",
                    caption
                )
            }
            val originalName = source.name
            val mime = MediaTypes.fromName(originalName)
            val ext = MediaTypes.safeExtension(originalName)
            val id = UUID.randomUUID().toString()
            val privateDir = File(context.filesDir, "attachments").apply { mkdirs() }
            val privateCopy = File(privateDir, if (ext.isEmpty()) id else "$id.$ext")
            val copied = try {
                copyStreaming(source, privateCopy)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                runCatching { privateCopy.delete() }
                return@withContext failure("无法提交：读取或复制文件失败（${error.message ?: "I/O 错误"}）", caption)
            }
            val attachment = Attachment(
                id = id,
                kind = MediaTypes.kindOf(mime),
                name = originalName,
                mimeType = mime,
                path = privateCopy.absolutePath,
                sizeBytes = copied
            )
            val download = exportToDownload(context, privateCopy, originalName)
            val label = extensionLabel(originalName)
            val toolText = buildString {
                append("已提交文件: ").append(originalName)
                append(" (").append(label).append(", ").append(humanSize(copied)).append(")\n")
                if (download.saved) {
                    append("已保存到: ").append(download.displayPath).append('\n')
                    append("文件将在回复下方以卡片展示。")
                } else {
                    append("未能保存到系统 Download 文件夹（").append(download.error ?: "未知错误").append("）。\n")
                    append("文件已在应用内以卡片展示，用户可以点击卡片打开。\n")
                    append("请如实告诉用户：文件没有出现在手机的 Download 文件夹里。")
                }
            }
            SubmissionResult(attachment = attachment, description = caption, error = null, toolText = toolText)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            failure("无法提交：${error.message ?: error.javaClass.simpleName}", caption)
        }
    }

    private fun failure(message: String, caption: String?) =
        SubmissionResult(attachment = null, description = caption, error = message, toolText = message)

    /** Streams [source] to [target] and returns the copied byte count. */
    private fun copyStreaming(source: File, target: File): Long {
        FileInputStream(source).use { input ->
            FileOutputStream(target).use { output ->
                return copyBounded(input, output, MAX_FILE_BYTES)
            }
        }
    }

    private fun copyBounded(input: InputStream, output: OutputStream, limit: Long): Long {
        val buffer = ByteArray(COPY_BUFFER)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > limit) throw IllegalStateException("文件过大")
            output.write(buffer, 0, n)
        }
        output.flush()
        return total
    }

    // ---------------------------------------------------------------------------------------
    // Public Download export
    // ---------------------------------------------------------------------------------------
    /** Outcome of an explicit user-triggered download from a preview or card. */
    data class DownloadSaveResult(val saved: Boolean, val displayPath: String?, val error: String?)

    /** Copies [source] into the public Download folder, keeping [displayName] as the file name. */
    suspend fun saveToDownload(
        context: Context,
        source: File,
        displayName: String
    ): DownloadSaveResult = withContext(Dispatchers.IO) {
        if (!source.exists() || !source.isFile) {
            return@withContext DownloadSaveResult(false, null, "文件不存在")
        }
        val outcome = exportToDownload(context, source, displayName)
        DownloadSaveResult(outcome.saved, outcome.displayPath, outcome.error)
    }


    private data class DownloadOutcome(
        val saved: Boolean,
        val displayPath: String?,
        val error: String?
    )

    /** Name of the public Download folder as users see it, e.g. `/storage/emulated/0/Download`. */
    private fun downloadDirPath(): String =
        "/storage/emulated/0/" + Environment.DIRECTORY_DOWNLOADS

    private fun exportToDownload(context: Context, source: File, originalName: String): DownloadOutcome {
        val safeName = sanitizeFileName(originalName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportMediaStore(context, source, safeName)
        } else {
            exportLegacy(context, source, safeName)
        }
    }

    /** API 29+: insert into MediaStore.Downloads, write, then clear IS_PENDING. No permission needed. */
    private fun exportMediaStore(context: Context, source: File, name: String): DownloadOutcome {
        val resolver = context.contentResolver
        var uri: Uri? = null
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, MediaTypes.fromName(name))
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val inserted = resolver.insert(collection, values)
                ?: return DownloadOutcome(false, null, "系统下载目录不可用")
            uri = inserted
            val stream = resolver.openOutputStream(inserted)
                ?: throw IllegalStateException("无法写入下载目录")
            stream.use { output ->
                FileInputStream(source).use { input ->
                    copyBounded(input, output, Long.MAX_VALUE)
                }
            }
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(inserted, done, null, null)
            // MediaStore renames on conflict ("report (1).xlsx"); read back the final display name.
            val finalName = queryDisplayName(resolver, inserted) ?: name
            DownloadOutcome(true, downloadDirPath() + "/" + finalName, null)
        } catch (cancel: CancellationException) {
            runCatching { uri?.let { resolver.delete(it, null, null) } }
            throw cancel
        } catch (error: Exception) {
            runCatching { uri?.let { resolver.delete(it, null, null) } }
            DownloadOutcome(false, null, error.message ?: error.javaClass.simpleName)
        }
    }

    private fun queryDisplayName(
        resolver: android.content.ContentResolver,
        uri: Uri
    ): String? = runCatching {
        resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    /** API < 29: write directly to the public Download folder and ask the media scanner to index it. */
    @Suppress("DEPRECATION")
    private fun exportLegacy(context: Context, source: File, name: String): DownloadOutcome {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val target = try {
            uniqueLegacyName(dir, name)
        } catch (error: Exception) {
            return DownloadOutcome(false, null, error.message ?: error.javaClass.simpleName)
        }
        return try {
            if (!dir.exists() && !dir.mkdirs()) {
                return DownloadOutcome(false, null, "无法创建 Download 目录（需要存储权限）")
            }
            FileInputStream(source).use { input ->
                FileOutputStream(target).use { output ->
                    copyBounded(input, output, Long.MAX_VALUE)
                }
            }
            runCatching {
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    arrayOf(target.absolutePath),
                    arrayOf(MediaTypes.fromName(name)),
                    null
                )
            }
            DownloadOutcome(true, downloadDirPath() + "/" + target.name, null)
        } catch (security: SecurityException) {
            runCatching { target.delete() }
            DownloadOutcome(false, null, "保存到 Download 需要存储权限（$name 已保留在应用内）")
        } catch (error: Exception) {
            runCatching { target.delete() }
            DownloadOutcome(false, null, error.message ?: error.javaClass.simpleName)
        }
    }

    /** Keeps existing files untouched and picks `name (1).ext`, `name (2).ext`, … */
    private fun uniqueLegacyName(dir: File, name: String): File {
        val base = name.substringBeforeLast('.', name)
        val dot = name.lastIndexOf('.')
        val ext = if (dot > 0) name.substring(dot) else ""
        var candidate = File(dir, name)
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index)$ext")
            index++
            if (index > 10_000) break
        }
        return candidate
    }

    /** Strips path separators and control characters so the name is safe for MediaStore/File. */
    private fun sanitizeFileName(name: String): String {
        val cleaned = name.replace('/', '_').replace('\\', '_').replace("\u0000", "")
            .trim().trimEnd('.')
        return cleaned.ifEmpty { "file" }.take(180)
    }

    /** `XLSX` / `PNG` / `MP4`; files without an extension fall back to `FILE`. */
    fun extensionLabel(name: String): String {
        val ext = MediaTypes.safeExtension(name)
        return ext.uppercase(Locale.ROOT).ifEmpty { "FILE" }
    }

    /** Human-readable size matching the tool reply (e.g. `12 KB`, `1.4 MB`). */
    fun humanSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return if (kb >= 100) "${kb.roundToInt()} KB" else "${trim1(kb)} KB"
        val mb = kb / 1024.0
        if (mb < 1024) return if (mb >= 100) "${mb.roundToInt()} MB" else "${trim1(mb)} MB"
        val gb = mb / 1024.0
        return "${trim1(gb)} GB"
    }

    private fun Double.roundToInt(): Long = kotlin.math.round(this).toLong()
    private fun trim1(value: Double): String {
        val rounded = kotlin.math.round(value * 10.0) / 10.0
        return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString()
        else String.format(Locale.US, "%.1f", rounded)
    }

    /** Label used on the card: `XLSX · 12 KB`. */
    fun attachmentLabel(name: String, sizeBytes: Long): String =
        extensionLabel(name) + " · " + humanSize(sizeBytes)

    /** Label for an already-built [Attachment] (prefers the stored name, falls back to mime type). */
    fun attachmentLabel(attachment: Attachment): String =
        attachmentLabel(attachment.name, attachment.sizeBytes)
}
