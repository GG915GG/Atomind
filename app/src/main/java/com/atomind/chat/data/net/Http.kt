package com.atomind.chat.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

object Net {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    val jsonMedia = "application/json; charset=utf-8".toMediaType()

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun body(jsonText: String): RequestBody = jsonText.toRequestBody(jsonMedia)

    fun obj(text: String): JsonObject? = try {
        json.parseToJsonElement(text).jsonObject
    } catch (_: Exception) {
        null
    }
}

fun JsonElement?.str(key: String): String? = try {
    this?.jsonObject?.get(key)?.jsonPrimitive?.contentOrNullSafe()
} catch (_: Exception) {
    null
}

fun JsonObject.strOrNull(key: String): String? = try {
    this[key]?.jsonPrimitive?.contentOrNullSafe()
} catch (_: Exception) {
    null
}

fun JsonObject.intOrNull(key: String): Int? = try {
    this[key]?.jsonPrimitive?.content?.toIntOrNull()
} catch (_: Exception) {
    null
}

fun JsonObject.boolOrNull(key: String): Boolean? = try {
    this[key]?.jsonPrimitive?.content?.toBooleanStrictOrNull()
} catch (_: Exception) {
    null
}

private fun JsonPrimitive.contentOrNullSafe(): String? =
    if (this is kotlinx.serialization.json.JsonNull) null else content

fun JsonObject.int(key: String, fallback: Int = 0): Int = intOrNull(key) ?: fallback

class ApiException(
    message: String,
    val statusCode: Int = 0,
    val raw: String? = null
) : Exception(message)

/** The SSE stream ended normally when [sawDone] is true, i.e. a literal `[DONE]` sentinel arrived. */
data class SseResult(val sawDone: Boolean)

/** Reads a Server-Sent-Events response, dispatching each `data:` payload as a String. */
suspend fun streamSse(request: Request, onPayload: suspend (String) -> Unit): SseResult =
    withContext(Dispatchers.IO) {
        val call = Net.client.newCall(request)
        val job = currentCoroutineContext().job
        job.invokeOnCompletion { call.cancel() }

        val response: Response = try {
            call.execute()
        } catch (e: IOException) {
            throw ApiException(describeIoError(e), 0)
        }

        response.use { resp ->
            if (!resp.isSuccessful) {
                val raw = try {
                    resp.body?.string()
                } catch (_: Exception) {
                    null
                }
                throw ApiException(extractError(raw) ?: "HTTP ${resp.code}", resp.code, raw)
            }
            val source = resp.body?.byteStream() ?: throw ApiException("Empty response body", resp.code)
            val reader = source.bufferedReader(Charsets.UTF_8)
            val data = StringBuilder()
            var sawDone = false
            while (!sawDone) {
                if (!job.isActive) break
                val line = try {
                    reader.readLine()
                } catch (e: IOException) {
                    if (!job.isActive) break else throw ApiException(describeIoError(e), 0)
                } ?: break

                when {
                    line.startsWith("data:") -> {
                        val payload = line.removePrefix("data:").trimStart()
                        if (data.isNotEmpty()) data.append('\n')
                        data.append(payload)
                    }

                    line.isBlank() -> {
                        if (data.isNotEmpty()) {
                            val payload = data.toString()
                            data.setLength(0)
                            if (payload.trim() == "[DONE]") {
                                sawDone = true
                            } else {
                                onPayload(payload)
                            }
                        }
                    }

                    line.startsWith(":") || line.startsWith("event:") || line.startsWith("id:") -> Unit
                    else -> {
                        // Some gateways omit the "data:" prefix on the JSON itself.
                        if (line.startsWith("{")) {
                            onPayload(line)
                        }
                    }
                }
            }
            // Trailing payload without a final blank line.
            if (!sawDone && data.isNotEmpty() && job.isActive) {
                val payload = data.toString()
                data.setLength(0)
                if (payload.trim() == "[DONE]") {
                    sawDone = true
                } else if (payload.trimStart().startsWith("{")) {
                    onPayload(payload)
                }
            }
            SseResult(sawDone)
        }
    }

fun describeIoError(e: IOException): String {
    val msg = e.message.orEmpty()
    return when {
        msg.contains("timeout", true) -> "Request timed out. Check the network or the base URL."
        msg.contains("Unable to resolve host", true) -> "Cannot resolve host: $msg"
        msg.contains("Failed to connect", true) || msg.contains("Connection refused", true) ->
            "Cannot connect to the server: $msg"
        msg.contains("SSL", true) || msg.contains("certificate", true) ->
            "TLS handshake failed: $msg"
        else -> msg.ifBlank { e.javaClass.simpleName }
    }
}

fun extractError(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val root = Net.obj(raw) ?: return raw.take(400)
    root["error"]?.let { err ->
        if (err is JsonPrimitive) return err.content
        val o = err as? JsonObject
        if (o != null) {
            val message = o.strOrNull("message")
            val type = o.strOrNull("type")
            if (message != null) return if (type != null) "$message ($type)" else message
        }
    }
    root.strOrNull("message")?.let { return it }
    root.strOrNull("detail")?.let { return it }
    return raw.take(400)
}
