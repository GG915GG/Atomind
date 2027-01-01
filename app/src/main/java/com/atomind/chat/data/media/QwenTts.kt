package com.atomind.chat.data.media

import android.util.Base64
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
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
 * Qwen-Audio-TTS (DashScope) client.
 *
 * Streaming uses the DashScope SSE protocol and reassembles every sentence from its base64 audio
 * chunks. Each completed sentence is cached as its own WAV and emitted to the player; the next
 * sentence is still being synthesized while the current WAV plays.
 */
object QwenTts {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    @Volatile private var activeCall: okhttp3.Call? = null

    data class Config(
        val apiKey: String,
        val baseUrl: String,
        val model: String,
        val voice: String,
        val instruction: String,
        val rate: Float,
        val pitch: Float,
        val volume: Int,
        val stream: Boolean
    )

    fun speechUrl(baseUrl: String): String = apiBase(baseUrl) + "/services/audio/tts/SpeechSynthesizer"
    fun customizationUrl(baseUrl: String): String = apiBase(baseUrl) + "/services/audio/tts/customization"

    private fun apiBase(baseUrl: String): String {
        var base = baseUrl.trim().trimEnd('/')
        if (base.isEmpty()) base = "https://dashscope.aliyuncs.com"
        return if (base.endsWith("/api/v1")) base else "$base/api/v1"
    }

    private fun cacheKey(config: Config, text: String): String =
        "$text|${config.model}|${config.voice}|${config.instruction}|${config.rate}|${config.pitch}|${config.volume}"

    private fun cacheFile(cacheDir: File, config: Config, text: String): File {
        val key = cacheKey(config, text)
        val name = Integer.toHexString(key.hashCode()) + "-${key.length}.wav"
        return File(File(cacheDir, "qwen-tts").apply { mkdirs() }, name)
    }

    private fun sentenceInput(config: Config, text: String): JSONObject {
        val input = JSONObject()
            .put("text", text)
            .put("voice", config.voice)
            .put("format", "wav")
            .put("sample_rate", 24000)
            .put("rate", config.rate.coerceIn(0.5f, 2.0f).toDouble())
            .put("pitch", config.pitch.coerceIn(0.5f, 2.0f).toDouble())
            .put("volume", config.volume.coerceIn(0, 100))
            .put("enable_markdown_filter", true)
        if (config.instruction.isNotBlank()) input.put("instruction", config.instruction)
        return input
    }

    fun streamWavs(config: Config, text: String, cacheDir: File): Flow<File> = flow {
        if (config.apiKey.isBlank()) error("Qwen TTS API key is empty")
        if (config.voice.isBlank()) error("Qwen TTS voice is empty")
        val sentences = LocalTts.splitSentences(text)
        val cached = sentences.map { cacheFile(cacheDir, config, it) }
        if (cached.isNotEmpty() && cached.all { isValidCache(it) }) {
            cached.forEach { emit(it) }
            return@flow
        }
        if (!config.stream) {
            val file = synthesizeNonStream(config, text, cacheDir)
            emit(file)
            return@flow
        }
        val body = JSONObject()
            .put("model", config.model)
            .put("input", sentenceInput(config, text))
            .toString()
        val request = Request.Builder()
            .url(speechUrl(config.baseUrl))
            .header("Authorization", "Bearer ${config.apiKey}")
            .header("X-DashScope-SSE", "enable")
            .post(body.toRequestBody(jsonType))
            .build()
        val call = client.newCall(request)
        activeCall = call
        android.util.Log.d("QwenTTS", "flow start hash=${cacheKey(config, text).hashCode()} chars=${text.length} voice=${config.voice.takeLast(12)}")
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string().orEmpty()
                    error("Qwen TTS HTTP ${response.code}: ${err.take(240)}")
                }
                val type = response.body?.contentType()?.toString().orEmpty()
                if (type.startsWith("application/json")) {
                    val raw = response.body?.string().orEmpty()
                    error("Qwen TTS error: ${raw.take(240)}")
                }
                val reader = BufferedReader(InputStreamReader(response.body!!.byteStream(), Charsets.UTF_8))
                var index = 0
                var sentenceText = ""
                val audio = ByteArrayOutputStream()
                var emittedInCurrentSentence = false
                var anySentenceEmitted = false
                var finalUrl = ""
                var finished = false
                while (!finished) {
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isBlank() || payload == "[DONE]") continue
                    val obj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                    val output = obj.optJSONObject("output")
                    val outType = output?.optString("type").orEmpty()
                    android.util.Log.d("QwenTTS", "event=$outType finish=${obj.optString("finish_reason")} audio=${audio.size()}")
                    when (outType) {
                        "sentence-begin" -> {
                            sentenceText = output?.optString("original_text").orEmpty()
                            audio.reset()
                            emittedInCurrentSentence = false
                        }
                        "sentence-synthesis" -> {
                            val data = output?.optJSONObject("audio")?.optString("data").orEmpty()
                            if (data.isNotBlank()) {
                                val chunk = runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull()
                                if (chunk != null) {
                                    if (audio.size() == 0) {
                                        android.util.Log.d(
                                            "QwenTTS",
                                            "sentence first bytes=${chunk.take(4).joinToString(",") { (it.toInt() and 0xFF).toString() }}"
                                        )
                                    }
                                    audio.write(chunk)
                                }
                            }
                        }
                        "sentence-end" -> {
                            val bytes = ensureWav(audio.toByteArray())
                            if (bytes.size > 44) {
                                val keyText = sentenceText.ifBlank { "sentence-${index}" }
                                val file = cacheFile(cacheDir, config, keyText)
                                if (!isValidCache(file)) file.writeBytes(bytes)
                                emit(file)
                                emittedInCurrentSentence = true
                                anySentenceEmitted = true
                            }
                            audio.reset()
                            index++
                        }
                        else -> {
                            // The final finish event also carries output.audio.url for the WHOLE
                            // reply. Ignore it when sentence files were already emitted; using
                            // both makes the reply play twice.
                            val url = output?.optJSONObject("audio")?.optString("url").orEmpty()
                            if (url.isNotBlank()) finalUrl = url
                        }
                    }
                    if (obj.optString("finish_reason") == "stop") {
                        finished = true
                    }
                }
                if (!anySentenceEmitted && finalUrl.isNotBlank()) {
                    val file = cacheFile(cacheDir, config, text)
                    if (!isValidCache(file)) file.writeBytes(ensureWav(download(finalUrl)))
                    emit(file)
                    anySentenceEmitted = true
                }
                if (!emittedInCurrentSentence && audio.size() > 44) {
                    val bytes = ensureWav(audio.toByteArray())
                    val file = cacheFile(cacheDir, config, sentenceText.ifBlank { text })
                    file.writeBytes(bytes)
                    emit(file)
                }
            }
        } finally {
            if (activeCall === call) activeCall = null
            android.util.Log.d("QwenTTS", "flow end hash=${cacheKey(config, text).hashCode()}")
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun synthesizeNonStream(config: Config, text: String, cacheDir: File): File =
        withContext(Dispatchers.IO) {
            val out = cacheFile(cacheDir, config, text)
            if (isValidCache(out)) return@withContext out
            val body = JSONObject()
                .put("model", config.model)
                .put("input", sentenceInput(config, text))
                .toString()
            val request = Request.Builder()
                .url(speechUrl(config.baseUrl))
                .header("Authorization", "Bearer ${config.apiKey}")
                .post(body.toRequestBody(jsonType))
                .build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Qwen TTS HTTP ${response.code}: ${raw.take(240)}")
                val obj = JSONObject(raw)
                val url = obj.optJSONObject("output")?.optJSONObject("audio")?.optString("url").orEmpty()
                if (url.isBlank()) error("Qwen TTS returned no audio URL: ${raw.take(200)}")
                val bytes = ensureWav(download(url))
                if (bytes.size <= 44) error("Qwen TTS returned ${bytes.size} bytes")
                out.writeBytes(bytes)
                out
            }
        }

    private fun download(url: String): ByteArray {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Qwen TTS audio download HTTP ${response.code}")
            return response.body?.bytes() ?: error("Qwen TTS returned an empty audio body")
        }
    }

    /** Creates a custom voice from a local audio WAV and waits until DashScope reports OK. */
    suspend fun enrollVoice(
        apiKey: String,
        baseUrl: String,
        targetModel: String,
        prefix: String,
        audioBytes: ByteArray,
        mime: String = "audio/wav",
        onStatus: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) error("Qwen TTS API key is empty")
        val data = "data:$mime;base64," + Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val create = JSONObject()
            .put("model", "voice-enrollment")
            .put(
                "input",
                JSONObject()
                    .put("action", "create_voice")
                    .put("target_model", targetModel)
                    .put("prefix", prefix)
                    .put("audio", data)
                    .put("language_hints", org.json.JSONArray().put("zh"))
            )
            .toString()
        val createRequest = Request.Builder()
            .url(customizationUrl(baseUrl))
            .header("Authorization", "Bearer $apiKey")
            .post(create.toRequestBody(jsonType))
            .build()
        val voiceId = client.newCall(createRequest).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Voice enrollment HTTP ${response.code}: ${raw.take(240)}")
            val obj = JSONObject(raw)
            val id = obj.optJSONObject("output")?.optString("voice_id").orEmpty()
            if (id.isBlank()) error("Voice enrollment returned no voice_id: ${raw.take(200)}")
            id
        }
        onStatus("voice_id: $voiceId, deploying…")
        for (attempt in 0 until 60) {
            val query = JSONObject()
                .put("model", "voice-enrollment")
                .put("input", JSONObject().put("action", "query_voice").put("voice_id", voiceId))
                .toString()
            val queryRequest = Request.Builder()
                .url(customizationUrl(baseUrl))
                .header("Authorization", "Bearer $apiKey")
                .post(query.toRequestBody(jsonType))
                .build()
            val status = client.newCall(queryRequest).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Voice query HTTP ${response.code}: ${raw.take(240)}")
                JSONObject(raw).optJSONObject("output")?.optString("status").orEmpty()
            }
            onStatus("$status")
            if (status.equals("OK", ignoreCase = true)) return@withContext voiceId
            if (status.equals("FAILED", ignoreCase = true) || status.equals("ERROR", ignoreCase = true)) {
                error("Voice deployment failed: $status")
            }
            Thread.sleep(1000)
        }
        error("Voice deployment timed out (voice_id=$voiceId)")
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

    /** DashScope's SSE `audio.data` chunks are raw PCM even when format=wav; wrap them. */
    private fun ensureWav(bytes: ByteArray): ByteArray {
        if (bytes.size >= 12 && isWav(bytes)) return bytes
        val header = makeWavHeader(sampleRate = 24000, channels = 1, dataSize = bytes.size.toLong())
        return header + bytes
    }

    private fun makeWavHeader(sampleRate: Int, channels: Int, dataSize: Long): ByteArray {
        val h = ByteArray(44)
        fun ascii(at: Int, s: String) { s.toByteArray(Charsets.US_ASCII).copyInto(h, at) }
        fun u16(at: Int, v: Int) { h[at] = (v and 0xFF).toByte(); h[at + 1] = ((v shr 8) and 0xFF).toByte() }
        fun u32(at: Int, v: Long) {
            h[at] = (v and 0xFF).toByte(); h[at + 1] = ((v shr 8) and 0xFF).toByte()
            h[at + 2] = ((v shr 16) and 0xFF).toByte(); h[at + 3] = ((v shr 24) and 0xFF).toByte()
        }
        ascii(0, "RIFF"); u32(4, 36 + dataSize); ascii(8, "WAVE"); ascii(12, "fmt ")
        u32(16, 16); u16(20, 1); u16(22, channels); u32(24, sampleRate.toLong())
        u32(28, sampleRate.toLong() * channels * 2); u16(32, channels * 2); u16(34, 16)
        ascii(36, "data"); u32(40, dataSize)
        return h
    }

    fun cancel() {
        activeCall?.cancel()
        activeCall = null
    }

    fun clearCache(cacheDir: File) {
        val dir = File(cacheDir, "qwen-tts")
        if (!dir.exists()) return
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }
}
