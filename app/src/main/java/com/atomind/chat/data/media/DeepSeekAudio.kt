package com.atomind.chat.data.media

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.atomind.chat.data.model.AppSettings
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Thin client for DeepSeek's standalone audio APIs:
 * - ASR: `POST {base}/tools/asr` (multipart, WAV/Ogg up to 8 MiB / 120 s)
 * - TTS: `POST {base}/tools/tts` (JSON, returns audio/wav)
 *
 * The base URL is taken from the user's own DeepSeek provider, so both calls reuse the regular API
 * key — no separate credential.
 */
object DeepSeekAudio {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    data class Target(val baseUrl: String, val key: String)

    /** Picks the first provider that points at DeepSeek and carries a key. */
    fun target(settings: AppSettings): Target? {
        val provider = settings.providers.firstOrNull {
            it.baseUrl.contains("deepseek.com", ignoreCase = true) && it.apiKey.isNotBlank()
        } ?: return null
        return Target(provider.baseUrl.trimEnd('/'), provider.apiKey)
    }

    fun asrUrl(baseUrl: String) = when {
        baseUrl.endsWith("/v1") -> "$baseUrl/tools/asr"
        else -> "$baseUrl/v1/tools/asr"
    }

    fun ttsUrl(baseUrl: String) = when {
        baseUrl.endsWith("/v1") -> "$baseUrl/tools/tts"
        else -> "$baseUrl/v1/tools/tts"
    }

    suspend fun transcribe(target: Target, wav: File): String = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", wav.name, wav.asRequestBody("audio/wav".toMediaType()))
            .build()
        val request = Request.Builder()
            .url(asrUrl(target.baseUrl))
            .header("Authorization", "Bearer ${target.key}")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("ASR HTTP ${response.code}: ${text.take(160)}")
            JSONObject(text).optString("text").trim()
        }
    }

    suspend fun synthesize(target: Target, text: String, voice: String): ByteArray = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("text", text)
            .put("voice_id", voice)
            .put("format", "wav")
            .put("filter_markdown", true)
            .toString()
        val url = ttsUrl(target.baseUrl)
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${target.key}")
            .post(payload.toRequestBody(jsonType))
            .build()
        android.util.Log.d("AtomindTTS", "POST $url text=${text.length} voice=$voice")
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val err = response.body?.string().orEmpty()
                android.util.Log.w("AtomindTTS", "HTTP ${response.code} ${response.header("Content-Type")} body=${err.take(300)}")
                error("TTS HTTP ${response.code}: ${err.take(160)}")
            }
            val bytes = response.body?.bytes() ?: error("TTS returned an empty body")
            android.util.Log.d(
                "AtomindTTS",
                "HTTP ${response.code} type=${response.header("Content-Type")} bytes=${bytes.size}"
            )
            val type = response.body?.contentType()?.type.orEmpty()
            if (type.isNotEmpty() && !type.startsWith("audio")) {
                error("TTS HTTP ${response.code}: ${String(bytes).take(160)}")
            }
            if (bytes.size <= 1024) error("TTS returned ${bytes.size} bytes")
            bytes
        }
    }

    fun cacheFile(cacheDir: File, text: String, voice: String): File {
        val name = Integer.toHexString((text + voice).hashCode()) + "-${text.length}.wav"
        return File(cacheDir, name.lowercase(Locale.ROOT))
    }

    // ---- streaming playback -------------------------------------------------------------

    private const val TTS_SAMPLE_RATE = 24_000

    @Volatile private var streamingCall: okhttp3.Call? = null
    @Volatile private var streamingTrack: AudioTrack? = null
    @Volatile private var streamingActive = false

    /**
     * Streams the reply through DeepSeek TTS and plays it as it arrives, mirroring the web client:
     * the endpoint returns raw PCM (24 kHz / mono / 16-bit) and the first bytes start playback
     * immediately instead of waiting for the whole clip.
     *
     * @param onStarted invoked once the first audio chunk is audible.
     */
    suspend fun streamSpeech(
        target: Target,
        text: String,
        voice: String,
        onStarted: () -> Unit,
    ) = withContext(Dispatchers.IO) {
        stopStreaming()
        val payload = JSONObject()
            .put("text", text)
            .put("voice_id", voice)
            .put("format", "pcm")
            .put("filter_markdown", true)
            .toString()
            .toRequestBody(jsonType)
        val request = Request.Builder()
            .url(ttsUrl(target.baseUrl))
            .header("Authorization", "Bearer ${target.key}")
            .post(payload)
            .build()
        android.util.Log.d("AtomindTTS", "stream POST ${request.url} text=${text.length} voice=$voice")

        var track: AudioTrack? = null
        var channels = 1
        streamingActive = true
        val call = client.newCall(request)
        streamingCall = call

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string().orEmpty()
                    android.util.Log.w("AtomindTTS", "stream HTTP ${response.code} body=${err.take(300)}")
                    error("TTS HTTP ${response.code}: ${err.take(160)}")
                }
                val type = response.body?.contentType()?.type.orEmpty()
                if (type.startsWith("application/json")) {
                    val raw = response.body?.string().orEmpty()
                    error("TTS error: ${raw.take(160)}")
                }
                val input = response.body?.byteStream() ?: error("TTS returned an empty body")
                val head = ByteArray(44)
                var headLen = 0
                while (headLen < head.size) {
                    val n = input.read(head, headLen, head.size - headLen)
                    if (n <= 0) break
                    headLen += n
                }
                val isWav = headLen >= 12 &&
                    head[0] == 'R'.code.toByte() && head[1] == 'I'.code.toByte() &&
                    head[2] == 'F'.code.toByte() && head[3] == 'F'.code.toByte() &&
                    head[8] == 'W'.code.toByte() && head[9] == 'A'.code.toByte() &&
                    head[10] == 'V'.code.toByte() && head[11] == 'E'.code.toByte()
                val sampleRate: Int
                if (isWav) {
                    if (headLen < 44) error("TTS WAV header was truncated")
                    channels = ((head[22].toInt() and 0xFF) or ((head[23].toInt() and 0xFF) shl 8)).coerceAtLeast(1)
                    sampleRate = ((head[24].toInt() and 0xFF) or
                        ((head[25].toInt() and 0xFF) shl 8) or
                        ((head[26].toInt() and 0xFF) shl 16) or
                        ((head[27].toInt() and 0xFF) shl 24)).coerceAtLeast(8_000)
                } else {
                    sampleRate = TTS_SAMPLE_RATE
                }
                android.util.Log.d("AtomindTTS", "stream format wav=$isWav rate=$sampleRate ch=$channels")
                val channelMask = if (channels >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
                val at = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(channelMask)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(
                        AudioTrack.getMinBufferSize(
                            sampleRate,
                            channelMask,
                            AudioFormat.ENCODING_PCM_16BIT,
                        ).coerceAtLeast(16 * 1024)
                    )
                    .build()
                track = at
                streamingTrack = at
                var started = false
                var total = 0L
                at.play()
                val firstPcm = if (isWav) head.copyOfRange(44, headLen) else head.copyOf(headLen)
                if (firstPcm.isNotEmpty()) {
                    var offset = 0
                    while (offset < firstPcm.size && streamingActive) {
                        val written = at.write(firstPcm, offset, firstPcm.size - offset)
                        if (written <= 0) break
                        offset += written
                    }
                    total += firstPcm.size
                }
                if (!started && total >= 8 * 1024) {
                    started = true
                    onStarted()
                }
                val buffer = ByteArray(8 * 1024)
                while (streamingActive) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    var offset = 0
                    while (offset < read && streamingActive) {
                        val written = at.write(buffer, offset, read - offset)
                        if (written <= 0) break
                        offset += written
                    }
                    total += read
                    if (!started && total >= 8 * 1024) {
                        started = true
                        onStarted()
                    }
                }
                android.util.Log.d("AtomindTTS", "stream done bytes=$total started=$started")
                if (!started && total > 0) onStarted()
                val totalFrames = total / (2L * channels)
                val durationMs = totalFrames * 1000L / sampleRate
                val deadline = System.currentTimeMillis() + durationMs + 10_000
                while (streamingActive && System.currentTimeMillis() < deadline) {
                    val played = runCatching { at.playbackHeadPosition.toLong() }.getOrDefault(0L)
                    if (played >= totalFrames) {
                        Thread.sleep(180)
                        break
                    }
                    Thread.sleep(20)
                }
            }
        } finally {
            streamingActive = false
            streamingCall = null
            streamingTrack = null
            runCatching { track?.pause() }
            runCatching { track?.flush() }
            runCatching { track?.release() }
        }
    }

    fun stopStreaming() {
        streamingActive = false
        runCatching { streamingCall?.cancel() }
        streamingCall = null
        val track = streamingTrack
        streamingTrack = null
        if (track != null) {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    fun isStreaming() = streamingActive

}
