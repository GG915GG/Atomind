package com.atomind.chat.data.media

import android.util.Base64
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * OpenAI-compatible TTS route (/v1/audio/speech).
 *
 * Default protocol is NDJSON:
 *   {"type":"audio","index":0,"text":"...","data":"<complete WAV base64>"}
 *   {"type":"done","sentences":4}
 *
 * The gateway also supports `stream_format=frames` (uint32 length + WAV) and the legacy
 * `stream_format=wav` (one RIFF header + raw PCM). Those are handled as fallbacks; the WAV
 * fallback re-requests each sentence non-streaming so AudioTrack never sees a mixed stream.
 */
object LocalTts {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    data class Config(val baseUrl: String, val model: String, val voice: String)

    @Volatile private var activeCall: okhttp3.Call? = null

    fun endpoint(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        return when {
            base.endsWith("/audio/speech") -> base
            base.endsWith("/v1") -> "$base/audio/speech"
            else -> "$base/v1/audio/speech"
        }
    }

    fun splitSentences(text: String): List<String> {
        val parts = text.split(Regex("(?<=[。！？!?；;\\n])"))
        val out = ArrayList<String>()
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.isNotEmpty()) out.add(trimmed)
        }
        if (out.isEmpty() && text.isNotBlank()) out.add(text.trim())
        return out
    }

    private fun cacheFile(cacheDir: File, config: Config, text: String): File {
        val name = Integer.toHexString((text + config.model + config.voice).hashCode()) +
            "-${text.length}.wav"
        return File(File(cacheDir, "tts").apply { mkdirs() }, name.lowercase(Locale.ROOT))
    }

    /** Emits one complete WAV file per sentence, cache-first. */
    fun streamWavs(config: Config, text: String, cacheDir: File): Flow<File> = flow {
        val sentences = splitSentences(text)
        val cached = sentences.map { cacheFile(cacheDir, config, it) }
        if (cached.isNotEmpty() && cached.all { isValidCache(it) }) {
            android.util.Log.d("AtomindTTS", "ndjson cache hit sentences=${cached.size}")
            cached.forEach { emit(it) }
            return@flow
        }

        val payload = JSONObject()
            .put("model", config.model.ifBlank { "tts-1" })
            .put("voice", config.voice.ifBlank { "alloy" })
            .put("input", text)
            .put("stream", true)
            .put("stream_format", "ndjson")
            .toString()
        val request = Request.Builder()
            .url(endpoint(config.baseUrl))
            .post(payload.toRequestBody(jsonType))
            .build()
        val call = client.newCall(request)
        activeCall = call
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val error = response.body?.string().orEmpty()
                    error("TTS HTTP ${response.code}: ${error.take(160)}")
                }
                val mediaType = response.body?.contentType()
                val type = mediaType?.toString().orEmpty()
                android.util.Log.d("AtomindTTS", "ndjson response type=$type")
                when {
                    type.contains("ndjson") -> readNdjson(response.body!!.byteStream(), config, cacheDir) { emit(it) }
                    type.contains("octet-stream") -> readFrames(response.body!!.byteStream(), config, cacheDir) { emit(it) }
                    type.startsWith("audio") -> {
                        // Legacy raw-PCM stream. Do not parse it on the client: ask for each
                        // sentence as a normal non-streaming WAV instead.
                        for (sentence in sentences) {
                            emit(synthesize(config, sentence, cacheDir))
                        }
                    }
                    else -> error("TTS returned unsupported content type: $type")
                }
            }
        } finally {
            if (activeCall === call) activeCall = null
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun readNdjson(
        stream: java.io.InputStream,
        config: Config,
        cacheDir: File,
        emit: suspend (File) -> Unit
    ) {
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                when (obj.optString("type")) {
                    "audio" -> {
                        val data = obj.optString("data")
                        if (data.isBlank()) continue
                        val wav = runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull() ?: continue
                        if (wav.size <= 44 || !isWav(wav)) {
                            android.util.Log.w("AtomindTTS", "ndjson bad wav size=${wav.size}")
                            continue
                        }
                        val sentence = obj.optString("text").ifBlank { "sentence-${obj.optInt("index")}" }
                        val file = cacheFile(cacheDir, config, sentence)
                        if (!isValidCache(file)) file.writeBytes(wav)
                        android.util.Log.d("AtomindTTS", "ndjson audio index=${obj.optInt("index")} bytes=${wav.size} file=${file.name}")
                        emit(file)
                    }
                    "done", "error" -> break
                }
            }
        }
    }

    private suspend fun readFrames(
        stream: java.io.InputStream,
        config: Config,
        cacheDir: File,
        emit: suspend (File) -> Unit
    ) {
        DataInputStream(stream).use { input ->
            while (true) {
                val length = runCatching { input.readInt() }.getOrNull() ?: break
                if (length == 0) break
                if (length < 0 || length > 32 * 1024 * 1024) error("Bad TTS frame length: $length")
                val wav = ByteArray(length)
                input.readFully(wav)
                if (!isWav(wav)) continue
                val file = cacheFile(cacheDir, config, "frame-${wav.size}-${wav.hashCode()}")
                if (!file.exists() || file.length() <= 44) file.writeBytes(wav)
                emit(file)
            }
        }
    }

    private suspend fun synthesize(config: Config, text: String, cacheDir: File): File =
        withContext(Dispatchers.IO) {
            val file = cacheFile(cacheDir, config, text)
            if (isValidCache(file)) return@withContext file
            val payload = JSONObject()
                .put("model", config.model.ifBlank { "tts-1" })
                .put("voice", config.voice.ifBlank { "alloy" })
                .put("response_format", "wav")
                .put("input", text)
                .put("stream", false)
                .toString()
            val request = Request.Builder()
                .url(endpoint(config.baseUrl))
                .post(payload.toRequestBody(jsonType))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val error = response.body?.string().orEmpty()
                    error("TTS HTTP ${response.code}: ${error.take(160)}")
                }
                val bytes = response.body?.bytes() ?: error("TTS returned an empty body")
                if (!isWav(bytes)) error("TTS returned a non-WAV body")
                file.writeBytes(bytes)
                file
            }
        }

    fun cancel() {
        activeCall?.cancel()
        activeCall = null
    }

    fun clearCache(cacheDir: File) {
        val dir = File(cacheDir, "tts")
        if (!dir.exists()) return
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun isValidCache(file: File): Boolean {
        if (!file.exists() || file.length() <= 44) return false
        val head = ByteArray(12)
        return runCatching {
            file.inputStream().use { it.read(head) }
            isWav(head)
        }.getOrDefault(false)
    }

    private fun isWav(bytes: ByteArray): Boolean =
        bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() && bytes[11] == 'E'.code.toByte()
}
