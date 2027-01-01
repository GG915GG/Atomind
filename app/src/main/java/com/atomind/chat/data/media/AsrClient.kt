package com.atomind.chat.data.media

import com.atomind.chat.data.model.AppSettings
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject

/**
 * Speech-to-text client with two independent routes:
 *
 * - [ROUTE_DEEPSEEK] (default): DeepSeek's standalone `POST {base}/v1/tools/asr`, authenticated
 *   with the user's DeepSeek key. When [AppSettings.asrApiKey] is blank the configured DeepSeek
 *   LLM provider is reused, so existing installs keep working with zero setup.
 * - [ROUTE_OPENAI] / [ROUTE_CUSTOM]: the standard OpenAI-compatible
 *   `POST {base}/audio/transcriptions` (multipart `file` + `model`), e.g. OpenAI Whisper,
 *   Groq, SiliconFlow, local whisper.cpp / faster-whisper servers.
 */
object AsrClient {

    const val ROUTE_DEEPSEEK = "deepseek"
    const val ROUTE_OPENAI = "openai"
    const val ROUTE_CUSTOM = "custom"

    const val DEFAULT_DEEPSEEK_BASE = "https://api.deepseek.com"
    const val DEFAULT_OPENAI_BASE = "https://api.openai.com/v1"
    const val DEFAULT_MODEL = "whisper-1"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    /** A resolved, ready-to-call ASR endpoint. */
    data class Target(
        val route: String,
        val baseUrl: String,
        val key: String,
        val model: String
    ) {
        val isDeepSeek: Boolean get() = route == ROUTE_DEEPSEEK
    }

    /** Normalises any stored route string to one of the three supported values. */
    fun normalizeRoute(route: String): String = when (route.lowercase()) {
        ROUTE_OPENAI -> ROUTE_OPENAI
        ROUTE_CUSTOM -> ROUTE_CUSTOM
        else -> ROUTE_DEEPSEEK
    }

    /** Whether voice input is usable right now, and where its credential comes from. */
    enum class Status { OWN_KEY, REUSED_DEEPSEEK, CONFIGURED_NO_KEY, UNCONFIGURED }

    fun status(settings: AppSettings): Status {
        val route = normalizeRoute(settings.asrRoute)
        if (target(settings) == null) return Status.UNCONFIGURED
        if (route == ROUTE_DEEPSEEK) {
            return if (settings.asrApiKey.isBlank()) Status.REUSED_DEEPSEEK else Status.OWN_KEY
        }
        return if (settings.asrApiKey.isBlank()) Status.CONFIGURED_NO_KEY else Status.OWN_KEY
    }

    /** Picks the first provider that points at DeepSeek and carries a key. */
    private fun deepSeekProvider(settings: AppSettings) =
        settings.providers.firstOrNull {
            it.baseUrl.contains("deepseek.com", ignoreCase = true) && it.apiKey.isNotBlank()
        }

    /**
     * Resolves the ASR endpoint from the user's settings.
     *
     * - deepseek: dedicated key first, else the DeepSeek LLM provider key. Empty base URL reuses
     *   that provider's base URL, else [DEFAULT_DEEPSEEK_BASE]. Returns null when no key exists.
     * - openai: [DEFAULT_OPENAI_BASE] unless overridden; needs a key.
     * - custom: user-supplied base URL is required; the key is optional (local servers).
     */
    fun target(settings: AppSettings): Target? {
        val route = normalizeRoute(settings.asrRoute)
        val base = settings.asrBaseUrl.trim().trimEnd('/')
        val model = settings.asrModel.trim().ifBlank { DEFAULT_MODEL }
        return when (route) {
            ROUTE_OPENAI -> {
                val key = settings.asrApiKey.trim()
                if (key.isBlank()) return null
                Target(route, base.ifBlank { DEFAULT_OPENAI_BASE }, key, model)
            }

            ROUTE_CUSTOM -> {
                if (base.isBlank()) return null
                Target(route, base, settings.asrApiKey.trim(), model)
            }

            else -> {
                val provider = deepSeekProvider(settings)
                val key = settings.asrApiKey.trim().ifBlank { provider?.apiKey.orEmpty().trim() }
                if (key.isBlank()) return null
                val url = base.ifBlank { provider?.baseUrl?.trim()?.trimEnd('/').orEmpty() }
                    .ifBlank { DEFAULT_DEEPSEEK_BASE }
                Target(ROUTE_DEEPSEEK, url, key, model)
            }
        }
    }

    /** URL of DeepSeek's standalone ASR endpoint (`/v1/tools/asr`, not duplicated when base ends in /v1). */
    fun asrUrl(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        return if (base.endsWith("/v1")) "$base/tools/asr" else "$base/v1/tools/asr"
    }

    /** URL of the OpenAI-compatible transcription endpoint (`/audio/transcriptions`). */
    fun transcriptionUrl(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        return if (base.endsWith("/v1")) "$base/audio/transcriptions" else "$base/v1/audio/transcriptions"
    }

    suspend fun transcribe(target: Target, wav: File): String = withContext(Dispatchers.IO) {
        if (target.isDeepSeek) transcribeDeepSeek(target, wav) else transcribeOpenAi(target, wav)
    }

    private fun transcribeDeepSeek(target: Target, wav: File): String {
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
            return JSONObject(text).optString("text").trim()
        }
    }

    private fun transcribeOpenAi(target: Target, wav: File): String {
        val builder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", wav.name, wav.asRequestBody("audio/wav".toMediaType()))
            .addFormDataPart("model", target.model)
        val requestBuilder = Request.Builder()
            .url(transcriptionUrl(target.baseUrl))
            .post(builder.build())
        if (target.key.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${target.key}")
        }
        client.newCall(requestBuilder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("ASR HTTP ${response.code}: ${text.take(160)}")
            val trimmed = text.trim()
            if (trimmed.startsWith("{")) {
                return JSONObject(trimmed).optString("text").trim()
            }
            return trimmed
        }
    }
}
