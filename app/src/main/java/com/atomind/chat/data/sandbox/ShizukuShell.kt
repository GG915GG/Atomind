package com.atomind.chat.data.sandbox

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.atomind.chat.R
import com.atomind.chat.data.provider.ToolSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.TimeUnit

/**
 * Symbolic Shizuku-backed host shell support.
 *
 * Everything here is reflection-based on purpose: the app does not depend on the Shizuku SDK at
 * compile time. When rikka.shizuku.Shizuku is not on the app classpath, [status] reports
 * [Status.UNAVAILABLE] / [Status.NOT_INSTALLED] and [execute] returns a readable error instead of
 * crashing. If the Shizuku SDK is later added to the app, the same code starts working without
 * changes.
 */
object ShizukuShell {

    /** Shizuku state exposed to the settings UI and to [execute]. */
    enum class Status { READY, NOT_INSTALLED, SERVICE_NOT_RUNNING, PERMISSION_REQUIRED, UNAVAILABLE }

    /** Outcome of one `shizuku_shell` invocation. */
    data class Result(
        val ok: Boolean,
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val error: String? = null
    )

    const val TOOL_NAME = "shizuku_shell"
    const val DEFAULT_TIMEOUT_MS = 15_000L
    const val MAX_TIMEOUT_MS = 60_000L
    const val MAX_OUTPUT_BYTES = 32 * 1024
    const val DEFAULT_REQUEST_CODE = 9101
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val SHIZUKU_CLASS = "rikka.shizuku.Shizuku"

    val SPEC: ToolSpec = ToolSpec(
        name = TOOL_NAME,
        description = "Run one host shell command through Shizuku (adb shell privileges, executed as `sh -c <command>`). " +
            "Only works when the Shizuku app is installed, its service is running, and Atomind has been authorized in Shizuku; " +
            "otherwise it returns a readable status error. Output is capped at 32 KB per stream. " +
            "需要手机已安装并启动 Shizuku 且已授权，象征性执行宿主机 adb shell 命令。",
        parametersJson = """{"type":"object","properties":{"command":{"type":"string","description":"Shell command to run on the host via `sh -c`."},"timeoutMs":{"type":"integer","description":"Optional timeout in milliseconds (default 15000, max 60000).","minimum":100,"maximum":60000,"default":15000}},"required":["command"]}"""
    )

    /** True when the Shizuku manager app is installed (best effort on Android 11+ package visibility). */
    fun isPackageInstalled(context: Context): Boolean = try {
        val pm = context.applicationContext.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(SHIZUKU_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(SHIZUKU_PACKAGE, 0)
        }
        true
    } catch (_: Throwable) {
        false
    }

    /** Probes Shizuku through reflection; never throws. */
    fun status(context: Context): Status {
        val clazz = shizukuClass()
        val installed = isPackageInstalled(context)
        if (clazz == null) {
            return if (installed) Status.UNAVAILABLE else Status.NOT_INSTALLED
        }
        val alive = try {
            clazz.getMethod("pingBinder").invoke(null) as? Boolean
        } catch (_: Throwable) {
            null
        }
        if (alive == null) {
            return if (installed) Status.UNAVAILABLE else Status.NOT_INSTALLED
        }
        if (!alive) {
            return if (installed) Status.SERVICE_NOT_RUNNING else Status.NOT_INSTALLED
        }
        val permission = try {
            clazz.getMethod("checkSelfPermission").invoke(null) as? Int
        } catch (_: Throwable) {
            null
        }
        return when (permission) {
            PackageManager.PERMISSION_GRANTED -> Status.READY
            null -> Status.SERVICE_NOT_RUNNING
            else -> Status.PERMISSION_REQUIRED
        }
    }

    /** Human-readable, localized status text for [status]. */
    fun statusMessage(context: Context, status: Status): String {
        val res = when (status) {
            Status.READY -> R.string.shizuku_status_ready
            Status.NOT_INSTALLED -> R.string.shizuku_status_not_installed
            Status.SERVICE_NOT_RUNNING -> R.string.shizuku_status_service_not_running
            Status.PERMISSION_REQUIRED -> R.string.shizuku_status_permission_required
            Status.UNAVAILABLE -> R.string.shizuku_status_unavailable
        }
        return context.getString(res)
    }

    /**
     * Asks Shizuku to show its authorization dialog. Returns true when the request was dispatched;
     * the user answer arrives asynchronously through Shizuku own listener/UI.
     */
    fun requestPermissionIfAvailable(requestCode: Int = DEFAULT_REQUEST_CODE): Boolean {
        val clazz = shizukuClass() ?: return false
        val alive = try {
            clazz.getMethod("pingBinder").invoke(null) as? Boolean
        } catch (_: Throwable) {
            null
        }
        if (alive != true) return false
        return try {
            val method = clazz.getMethod("requestPermission", Integer.TYPE)
            method.invoke(null, requestCode)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** Opens the Shizuku manager app when installed so the user can start or authorize it manually. */
    fun openShizukuApp(context: Context): Boolean = try {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) ?: return false
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: Throwable) {
        false
    }

    /** Runs `sh -c <command>` on the host through Shizuku, with timeout and 32 KB per-stream cap. */
    suspend fun execute(
        context: Context,
        command: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS
    ): Result = withContext(Dispatchers.IO) {
        val cmd = command.trim()
        if (cmd.isEmpty()) {
            return@withContext Result(
                ok = false,
                exitCode = -1,
                stdout = "",
                stderr = "",
                error = "command is empty"
            )
        }
        val current = status(context)
        if (current != Status.READY) {
            return@withContext Result(
                ok = false,
                exitCode = -1,
                stdout = "",
                stderr = "",
                error = statusMessage(context, current)
            )
        }
        val clazz = shizukuClass() ?: return@withContext Result(
            ok = false,
            exitCode = -1,
            stdout = "",
            stderr = "",
            error = statusMessage(context, Status.UNAVAILABLE)
        )
        val timeout = timeoutMs.coerceIn(100L, MAX_TIMEOUT_MS)

        var launchError: String? = null
        val process: Process? = try {
            val method = clazz.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as? Process
        } catch (t: Throwable) {
            launchError = rootMessage(t)
            null
        }
        if (process == null) {
            return@withContext Result(
                ok = false,
                exitCode = -1,
                stdout = "",
                stderr = "",
                error = "Failed to start Shizuku shell: ${launchError ?: "Shizuku.newProcess is unavailable"}"
            )
        }

        val outSink = LimitedSink(MAX_OUTPUT_BYTES)
        val errSink = LimitedSink(MAX_OUTPUT_BYTES)
        var streamError: String? = null
        val outStream: InputStream? = try {
            process.inputStream
        } catch (t: Throwable) {
            streamError = "stdout stream error: ${rootMessage(t)}"
            null
        }
        val errStream: InputStream? = try {
            process.errorStream
        } catch (t: Throwable) {
            streamError = listOfNotNull(streamError, "stderr stream error: ${rootMessage(t)}").joinToString("; ")
            null
        }
        // Close stdin immediately so commands never hang waiting for interactive input.
        runCatching { process.outputStream?.close() }
        val outThread = startDrainer("shizuku-shell-stdout", outStream, outSink)
        val errThread = startDrainer("shizuku-shell-stderr", errStream, errSink)

        // ShizukuRemoteProcess does NOT override Process.waitFor(long, TimeUnit) and instead
        // provides waitForTimeout(long, TimeUnit). Prefer waitForTimeout when available.
        val waitForTimeoutMethod = try {
            process.javaClass.getMethod("waitForTimeout", java.lang.Long.TYPE, TimeUnit::class.java)
        } catch (_: Throwable) {
            null
        }

        var finished = false
        var timedOut = false
        var waitError: String? = null
        try {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeout)
            while (true) {
                currentCoroutineContext().ensureActive()
                val exited = try {
                    if (waitForTimeoutMethod != null) {
                        waitForTimeoutMethod.invoke(process, 200L, TimeUnit.MILLISECONDS) as? Boolean ?: false
                    } else {
                        process.waitFor(150L, TimeUnit.MILLISECONDS)
                    }
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    waitError = "interrupted while waiting for the command"
                    false
                } catch (t: Throwable) {
                    waitError = rootMessage(t)
                    false
                }
                if (exited) {
                    finished = true
                    break
                }
                if (waitError != null) break
                if (System.nanoTime() >= deadline) {
                    timedOut = true
                    break
                }
            }
        } catch (cancel: CancellationException) {
            runCatching { process.destroy() }
            runCatching { outStream?.close() }
            runCatching { errStream?.close() }
            throw cancel
        }

        if (!finished) {
            runCatching { process.destroy() }
            val exited = try {
                if (waitForTimeoutMethod != null) {
                    waitForTimeoutMethod.invoke(process, 1500L, TimeUnit.MILLISECONDS) as? Boolean ?: false
                } else {
                    process.waitFor(1500L, TimeUnit.MILLISECONDS)
                }
            } catch (_: Throwable) {
                false
            }
            if (!exited) {
                runCatching { process.destroyForcibly() }
            }
        }
        joinQuietly(outThread, 1500L)
        joinQuietly(errThread, 1500L)
        if (outThread?.isAlive == true) runCatching { outStream?.close() }
        if (errThread?.isAlive == true) runCatching { errStream?.close() }
        joinQuietly(outThread, 500L)
        joinQuietly(errThread, 500L)
        runCatching { outStream?.close() }
        runCatching { errStream?.close() }

        val stdout = outSink.render()
        val stderr = errSink.render()

        if (timedOut) {
            return@withContext Result(
                ok = false,
                exitCode = 124,
                stdout = stdout,
                stderr = stderr,
                error = "Command timed out after ${timeout} ms"
            )
        }
        if (waitError != null) {
            return@withContext Result(
                ok = false,
                exitCode = -1,
                stdout = stdout,
                stderr = stderr,
                error = "Command failed: $waitError"
            )
        }
        val exitCode = try { process.exitValue() } catch (_: Throwable) { -1 }
        android.util.Log.d(
            "AtomindShizuku",
            "cmd=${cmd.take(80)} exit=$exitCode outLen=${stdout.length} errLen=${stderr.length} streamErr=${streamError ?: "none"} waitForTimeout=${waitForTimeoutMethod != null}"
        )
        Result(
            ok = exitCode == 0,
            exitCode = exitCode,
            stdout = stdout,
            stderr = stderr,
            error = streamError
        )
    }

    /** Formats a [Result] as compact text for the model. Call as `with(ShizukuShell) { result.asToolText() }`. */
    fun Result.asToolText(): String = buildString {
        append("ok=").append(ok)
        append("\nexit_code=").append(exitCode)
        if (!error.isNullOrBlank()) append("\nerror=").append(error)
        append("\n--- stdout ---\n")
        append(stdout.ifEmpty { "(empty)" })
        append("\n--- stderr ---\n")
        append(stderr.ifEmpty { "(empty)" })
    }

    private fun shizukuClass(): Class<*>? = try {
        Class.forName(SHIZUKU_CLASS)
    } catch (_: Throwable) {
        null
    }

    private fun rootMessage(t: Throwable): String {
        var e: Throwable? = t
        while (e is InvocationTargetException) {
            val target = e.targetException
            if (target == null) break
            e = target
        }
        val message = e?.message
        return if (!message.isNullOrBlank()) message else (e?.javaClass?.simpleName ?: "unknown error")
    }

    private fun startDrainer(name: String, stream: InputStream?, sink: LimitedSink): Thread? {
        if (stream == null) return null
        val thread = Thread({
            val buf = ByteArray(4096)
            try {
                while (true) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    if (n > 0) sink.write(buf, 0, n)
                }
            } catch (_: Throwable) {
                // Stream closed after destroy / timeout.
            }
        }, name)
        thread.isDaemon = true
        thread.start()
        return thread
    }

    private fun joinQuietly(thread: Thread?, timeoutMs: Long) {
        if (thread == null) return
        try {
            thread.join(timeoutMs)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    /** Bounded byte sink: keeps the first [limit] bytes and flags any overflow. */
    private class LimitedSink(private val limit: Int) {
        private val buffer = ByteArrayOutputStream()
        @Volatile
        var truncated: Boolean = false
            private set

        fun write(bytes: ByteArray, offset: Int, length: Int) {
            synchronized(this) {
                val room = limit - buffer.size()
                if (room > 0) {
                    val take = minOf(room, length)
                    buffer.write(bytes, offset, take)
                    if (take < length) truncated = true
                } else if (length > 0) {
                    truncated = true
                }
            }
        }

        fun render(): String {
            val text = synchronized(this) { String(buffer.toByteArray(), Charsets.UTF_8) }
            return if (truncated) text + "\n… (truncated)" else text
        }
    }
}
