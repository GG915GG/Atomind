package com.atomind.chat.data.commands

import com.atomind.chat.data.net.describeIoError
import com.atomind.chat.data.net.extractError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

/** Result of a llama.cpp KV/prompt cache erase. [slots] are the slot ids that were erased. */
sealed interface KvEraseResult {
    /** [fallback] is true when `/slots` could not be listed and slot 0 was erased blindly. */
    data class Success(val slots: List<Int>, val fallback: Boolean) : KvEraseResult
    data class Failure(val message: String) : KvEraseResult
}

/**
 * Local-only controls for the llama.cpp HTTP server the app talks to as an OpenAI-compatible
 * provider. Kept free of Android APIs so the URL/JSON/HTTP logic is unit-testable.
 */
object LocalModelControl {

    private val LOCAL_HOSTS = setOf("127.0.0.1", "localhost", "::1", "[::1]", "10.0.2.2")

    /**
     * Host of [baseUrl], or null when it cannot be parsed. The user-info part is dropped first so
     * `http://127.0.0.1@evil.example/v1` can never be mistaken for a loopback endpoint.
     */
    fun hostOf(baseUrl: String): String? {
        val raw = withScheme(baseUrl.trim())
        if (raw.isEmpty()) return null
        return try {
            val uri = URI(raw)
            val host = uri.host ?: return null
            host.lowercase()
        } catch (_: Exception) {
            null
        }
    }

    /** Users sometimes omit the scheme (`127.0.0.1:18090/v1`); assume http for parsing only. */
    private fun withScheme(raw: String): String =
        if (raw.isEmpty() || raw.contains("://")) raw else "http://$raw"

    /** Local iff the provider base URL points at this device, the emulator host, or loopback. */
    fun isLocalProvider(baseUrl: String): Boolean {
        val host = hostOf(baseUrl) ?: return false
        return host in LOCAL_HOSTS
    }

    /**
     * llama.cpp server root derived from the OpenAI base URL: drops the trailing `/v1` (and any
     * other path), query and fragment, and keeps scheme://host:port.
     * `http://127.0.0.1:18090/v1` -> `http://127.0.0.1:18090`.
     */
    fun serverRoot(baseUrl: String): String? {
        val raw = withScheme(baseUrl.trim())
        if (raw.isEmpty()) return null
        return try {
            val uri = URI(raw)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host ?: return null
            val port = uri.port
            val hostPart = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
            if (port > 0) "$scheme://$hostPart:$port" else "$scheme://$hostPart"
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Slot ids from a llama.cpp `GET /slots` body: a JSON array of objects with an integer "id".
     * Returns null when the body is not a JSON array at all (endpoint missing / error page).
     */
    fun parseSlotIds(body: String): List<Int>? {
        val trimmed = body.trim()
        if (!trimmed.startsWith("[")) return null
        return try {
            val arr = org.json.JSONArray(trimmed)
            val ids = LinkedHashSet<Int>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.has("id") && !obj.isNull("id")) {
                    val id = obj.optInt("id", Int.MIN_VALUE)
                    if (id != Int.MIN_VALUE) ids += id
                }
            }
            ids.toList()
        } catch (_: Exception) {
            null
        }
    }

    /** `POST {root}/slots/{id}?action=erase` URL for one slot. */
    fun eraseUrl(root: String, slotId: Int): String =
        "${root.trimEnd('/')}/slots/$slotId?action=erase"

    /** `GET {root}/slots` URL. */
    fun slotsUrl(root: String): String = "${root.trimEnd('/')}/slots"

    /** Bounded client: the streaming client in Net has infinite read/call timeouts. */
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private class HttpOutcome(val code: Int, val body: String, val error: String?)

    private suspend fun call(request: Request): HttpOutcome {
        val job = currentCoroutineContext()[kotlinx.coroutines.Job]
        val httpCall = client.newCall(request)
        job?.invokeOnCompletion { httpCall.cancel() }
        try {
            httpCall.execute().use { resp ->
                val text = try {
                    resp.body?.string().orEmpty()
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    return HttpOutcome(resp.code, "", describeIoError(e))
                }
                val error = if (resp.isSuccessful) null else {
                    extractError(text) ?: text.take(300).ifBlank { "HTTP ${resp.code}" }
                }
                return HttpOutcome(resp.code, text, error)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            return HttpOutcome(0, "", describeIoError(e))
        }
    }

    /**
     * Erases the llama.cpp prompt/KV cache: lists `GET /slots`, then `POST /slots/{id}?action=erase`
     * for every slot. Falls back to erasing slot 0 when `/slots` is unavailable or lists nothing.
     * Never reports success unless the server answered 2xx. Cancellation is rethrown.
     */
    suspend fun eraseKvCache(baseUrl: String): KvEraseResult = withContext(Dispatchers.IO) {
        val root = serverRoot(baseUrl)
            ?: return@withContext KvEraseResult.Failure("无效的本地服务地址：$baseUrl")
        currentCoroutineContext().ensureActive()

        val listRequest = Request.Builder().url(slotsUrl(root)).get().build()
        val listed = call(listRequest)
        currentCoroutineContext().ensureActive()
        val slots: List<Int>
        val fallback: Boolean
        if (listed.code == 200) {
            val ids = parseSlotIds(listed.body)
            if (ids != null && ids.isNotEmpty()) {
                slots = ids
                fallback = false
            } else {
                slots = listOf(0)
                fallback = true
            }
        } else {
            slots = listOf(0)
            fallback = true
        }

        val erased = mutableListOf<Int>()
        val failures = mutableListOf<String>()
        // When the slot list could not be read, keep that error alongside the slot-0 attempt so a
        // failure shows why the server's /slots endpoint was unusable.
        val listError: String? = if (fallback) {
            if (listed.code != 200) "GET /slots: ${listed.error ?: "HTTP ${listed.code}"}"
            else "GET /slots: no slot ids in response"
        } else null
        for (id in slots) {
            currentCoroutineContext().ensureActive()
            val eraseRequest = Request.Builder()
                .url(eraseUrl(root, id))
                .post(ByteArray(0).toRequestBody(null))
                .build()
            val outcome = call(eraseRequest)
            currentCoroutineContext().ensureActive()
            if (outcome.code in 200..299) {
                erased += id
            } else {
                failures += "slot $id: ${outcome.error ?: "HTTP ${outcome.code}"}"
            }
        }
        when {
            erased.isNotEmpty() && failures.isEmpty() ->
                KvEraseResult.Success(erased, fallback)
            erased.isNotEmpty() ->
                KvEraseResult.Failure("部分槽位清空失败（已清空 slot ${erased.joinToString(", ")}）：${failures.joinToString("; ")}")
            else -> KvEraseResult.Failure(
                (listOfNotNull(listError) + failures).joinToString("; ")
            )
        }
    }
}
