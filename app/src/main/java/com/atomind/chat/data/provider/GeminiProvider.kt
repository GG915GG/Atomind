package com.atomind.chat.data.provider

import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.Efforts
import com.atomind.chat.data.model.MediaTypes
import com.atomind.chat.data.model.ProviderConfig
import com.atomind.chat.data.model.RemoteModelMeta
import com.atomind.chat.data.model.Role
import com.atomind.chat.data.model.Usage
import com.atomind.chat.data.net.ApiException
import com.atomind.chat.data.net.Net
import com.atomind.chat.data.net.describeIoError
import com.atomind.chat.data.net.extractError
import com.atomind.chat.data.net.streamSse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Adapter for Google Gemini's `streamGenerateContent` REST endpoint.
 *
 * Protocol details that drive the shape of this file:
 *  - Auth rides on the `x-goog-api-key` header (no query parameter, so keys never land in logs).
 *  - Model ids arrive as `models/<id>`; the wire path needs just `<id>`.
 *  - Thinking is a per-family knob: `gemini-3*` takes a coarse level, 2.5 models take a token
 *    budget (0 disables), everything else gets no `thinkingConfig` at all.
 *  - Consecutive same-role turns are merged and the history has to open with a user turn.
 */
class GeminiProvider : LlmProvider {

    override val protocolName: String = "Gemini"

    // ---------------------------------------------------------------- model list

    override suspend fun listModels(provider: ProviderConfig): List<RemoteModelMeta> {
        val base = requireBaseUrl(provider)
        val path = provider.modelsPath?.takeIf { it.isNotBlank() } ?: MODELS_PATH
        val request = try {
            Request.Builder()
                .url(joinUrl(base, path))
                .get()
                .withGeminiHeaders(provider)
                .build()
        } catch (e: IllegalArgumentException) {
            throw ApiException("Invalid Gemini endpoint URL: ${e.message}", 0)
        }

        val raw = executeJson(request)
        val root = Net.obj(raw)
            ?: throw ApiException("Gemini returned an unexpected model list.", 0, raw.take(400))
        val models = root.arrayOrNull("models") ?: return emptyList()

        return buildList(models.size) {
            for (element in models) {
                val item = element as? JsonObject ?: continue
                val name = item.strOrNull("name")?.trim().orEmpty()
                val id = name.substringAfterLast('/').trim()
                if (id.isEmpty()) continue
                if (!supportsGenerateContent(item)) continue
                add(
                    RemoteModelMeta(
                        id = id,
                        displayName = item.strOrNull("displayName")
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() },
                        contextWindow = item.intOrNull("inputTokenLimit"),
                        description = item.strOrNull("description")
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                    )
                )
            }
        }
    }

    private fun supportsGenerateContent(model: JsonObject): Boolean {
        val methods = model.arrayOrNull("supportedGenerationMethods") ?: return false
        return methods.any { (it as? JsonPrimitive)?.contentOrNull == "generateContent" }
    }

    // ---------------------------------------------------------------- completion

    override fun stream(request: ChatRequest): Flow<StreamEvent> = channelFlow {
        val provider = request.provider
        val base = provider.baseUrl.trim()
        if (base.isEmpty()) {
            send(
                StreamEvent.Failed(
                    "The Gemini provider \"${provider.name}\" has no base URL. " +
                        "Add one in the provider settings."
                )
            )
            return@channelFlow
        }
        val modelId = normalizeModelId(request.model.id)
        if (modelId.isEmpty()) {
            send(StreamEvent.Failed("No model is selected for the Gemini provider \"${provider.name}\"."))
            return@channelFlow
        }

        // Reading attachment bytes happens on IO; the flow itself may be collected from the UI.
        val body = try {
            withContext(Dispatchers.IO) { buildChatBody(request, modelId) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(StreamEvent.Failed("Could not prepare the Gemini request: ${describe(e)}"))
            return@channelFlow
        }
        if (body == null) {
            send(StreamEvent.Failed(NO_CONTENT))
            return@channelFlow
        }

        val httpRequest = try {
            Request.Builder()
                .url(joinUrl(base, "/models/$modelId:streamGenerateContent?alt=sse"))
                .post(Net.body(body))
                .withGeminiHeaders(provider)
                .build()
        } catch (e: IllegalArgumentException) {
            send(StreamEvent.Failed("Invalid Gemini endpoint URL: ${e.message}", 0))
            return@channelFlow
        }

        var finishReason: String? = null
        var blockReason: String? = null
        val pendingCalls = ArrayList<JsonObject>()
        // Gemini 3 puts the tool-round-trip signature on the thought part, which can arrive
        // before the functionCall part; remember the latest one seen in this stream.
        var lastThoughtSignature: String? = null
        var failure: StreamEvent.Failed? = null

        try {
            streamSse(httpRequest) { payload ->
                for (event in parsePayload(payload)) {
                    if (blockReason != null || failure != null) break

                    val safetyBlock = event.objectOrNull("promptFeedback")?.strOrNull("blockReason")
                    if (!safetyBlock.isNullOrBlank()) {
                        blockReason = safetyBlock
                        break
                    }

                    val apiError = event.objectOrNull("error")
                    if (apiError != null) {
                        failure = StreamEvent.Failed(
                            apiError.strOrNull("message") ?: "Gemini returned an unknown error."
                        )
                        break
                    }

                    val candidate = (event.arrayOrNull("candidates")?.firstOrNull()) as? JsonObject
                    if (candidate != null) {
                        candidate.strOrNull("finishReason")
                            ?.takeIf { it.isNotBlank() }
                            ?.let { finishReason = it }

                        val parts = candidate.objectOrNull("content")?.arrayOrNull("parts")
                        if (parts != null) {
                            for (partElement in parts) {
                                val part = partElement as? JsonObject ?: continue
                                part.strOrNull("thoughtSignature")
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { lastThoughtSignature = it }
                                val call = part.objectOrNull("functionCall")
                                if (call != null) {
                                    val name = call.strOrNull("name")?.trim().orEmpty()
                                    if (name.isNotEmpty()) {
                                        val args = call.objectOrNull("args") ?: JsonObject(emptyMap())
                                        // Gemini 3 rejects a tool round-trip unless the exact
                                        // thoughtSignature of the call is echoed back, so keep it.
                                        val signature = part.strOrNull("thoughtSignature")
                                            ?: call.strOrNull("thoughtSignature")
                                            ?: lastThoughtSignature
                                        pendingCalls.add(
                                            buildJsonObject {
                                                put("id", "call_${pendingCalls.size}")
                                                putJsonObject("function") {
                                                    put("name", name)
                                                    put("arguments", args.toString())
                                                }
                                                if (!signature.isNullOrBlank()) {
                                                    put("thoughtSignature", signature)
                                                }
                                            }
                                        )
                                    }
                                    continue
                                }
                                val text = part.strOrNull("text") ?: continue
                                if (text.isEmpty()) continue
                                if (part.booleanOrNull("thought") == true) {
                                    send(StreamEvent.Reasoning(text))
                                } else {
                                    send(StreamEvent.Text(text))
                                }
                            }
                        }
                    }

                    val usage = event.objectOrNull("usageMetadata")
                    if (usage != null) {
                        val prompt = usage.intOrNull("promptTokenCount")
                        val completion = usage.intOrNull("candidatesTokenCount")
                        val total = usage.intOrNull("totalTokenCount")
                        if (prompt != null || completion != null || total != null) {
                            send(
                                StreamEvent.TokenUsage(
                                    Usage(
                                        promptTokens = prompt ?: 0,
                                        completionTokens = completion ?: 0,
                                        totalTokens = total ?: 0
                                    )
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw e
        }

        if (failure == null && blockReason == null && finishReason == null) {
            throw java.io.EOFException("The Gemini stream ended before a finishReason.")
        }
        val reportedFailure = failure
        val reportedBlock = blockReason
        when {
            reportedFailure != null -> send(reportedFailure)
            reportedBlock != null -> send(
                StreamEvent.Failed("Gemini blocked the response: $reportedBlock")
            )

            else -> {
                if (pendingCalls.isNotEmpty()) {
                    val calls = JsonArray(pendingCalls.toList())
                    send(StreamEvent.ToolCalls(calls.toString()))
                }
                send(StreamEvent.Finished(finishReason))
            }
        }
    }

    // ---------------------------------------------------------------- request body

    /** Builds the JSON body, or `null` when the conversation carries nothing the API can accept. */
    private fun buildChatBody(request: ChatRequest, modelId: String): String? {
        val contents = buildContents(request.turns)
        if (contents.isEmpty()) return null

        val generationConfig = buildGenerationConfig(request, modelId)

        return buildJsonObject {
            putJsonArray("contents") {
                for (message in contents) {
                    addJsonObject {
                        put("role", message.role)
                        putJsonArray("parts") {
                            for (part in message.parts) add(part)
                        }
                    }
                }
            }

            request.systemPrompt?.takeIf { it.isNotBlank() }?.let { system ->
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") {
                        addJsonObject { put("text", system) }
                    }
                }
            }

            if (generationConfig != null) put("generationConfig", generationConfig)

            if (request.tools.isNotEmpty()) {
                putJsonArray("tools") {
                    addJsonObject {
                        putJsonArray("functionDeclarations") {
                            for (tool in request.tools) {
                                addJsonObject {
                                    put("name", tool.name)
                                    put("description", tool.description)
                                    runCatching {
                                        Net.json.parseToJsonElement(tool.parametersJson)
                                    }.getOrNull()?.let { put("parameters", it) }
                                }
                            }
                        }
                    }
                }
            }

            mergeExtraBody(this, request.provider.extraBodyJson)
        }.toString()
    }

    private fun buildGenerationConfig(request: ChatRequest, modelId: String): JsonObject? {
        val config = buildJsonObject {
            request.temperature?.let { put("temperature", it) }
            request.topP?.let { put("topP", it) }
            request.model.maxOutputTokens?.takeIf { it > 0 }?.let { put("maxOutputTokens", it) }
            thinkingConfig(request.model, request.effortId, modelId)?.let { put("thinkingConfig", it) }
        }
        return config.takeIf { it.isNotEmpty() }
    }

    /**
     * `gemini-3*` exposes a coarse thinking level, the 2.5 family exposes a token budget, and older
     * models have no thinking controls at all. `null` means "leave the vendor default alone".
     */
    private fun thinkingConfig(
        model: com.atomind.chat.data.model.ModelInfo,
        effortId: String?,
        modelId: String
    ): JsonObject? {
        val level = effortId?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val id = modelId.lowercase()

        // A user-mapped API value wins over the family defaults: a numeric value is a token
        // budget, anything else is a coarse thinking level string.
        val custom = model.effortApiValues[level]?.takeIf { it.isNotBlank() }
            ?: model.effortApiValues.entries
                .firstOrNull { it.key.equals(level, ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }
        if (custom != null) {
            val budget = custom.toIntOrNull()
            return if (budget != null && budget >= 0) {
                buildJsonObject { put("thinkingBudget", budget) }
            } else {
                buildJsonObject { put("thinkingLevel", custom) }
            }
        }

        if (id.startsWith(GEMINI_3_PREFIX)) {
            return when (level) {
                Efforts.MINIMAL, Efforts.LOW -> buildJsonObject { put("thinkingLevel", LEVEL_LOW) }
                Efforts.MEDIUM, Efforts.HIGH, Efforts.XHIGH, Efforts.MAX ->
                    buildJsonObject { put("thinkingLevel", LEVEL_HIGH) }

                // Gemini 3 only exposes coarse levels; there is no documented "off", so leave
                // the vendor default alone instead of sending an invalid budget.
                Efforts.NONE -> null
                else -> null
            }
        }

        if (id.contains(GEMINI_25_MARKER)) {
            // Negative budgets mean "no mapping for this level"; leave the vendor default alone then.
            val budget = Efforts.geminiBudget(level)
            if (budget < 0) return null
            return buildJsonObject { put("thinkingBudget", budget) }
        }

        return null
    }

    /** Drops system turns, merges consecutive same-role turns and forces a user turn first. */
    private fun buildContents(turns: List<ChatTurn>): List<WireMessage> {
        val merged = ArrayList<WireMessage>()
        for (turn in turns) {
            val role = when (turn.role) {
                Role.USER -> ROLE_USER
                Role.ASSISTANT -> ROLE_MODEL
                // Function results travel back as a user turn on Gemini.
                Role.TOOL -> ROLE_USER
                // The system prompt travels in the top-level "systemInstruction" field.
                Role.SYSTEM -> null
            } ?: continue

            val parts = if (turn.role == Role.TOOL) {
                listOf(functionResponsePart(turn))
            } else {
                buildParts(turn) + functionCallParts(turn.toolCalls)
            }
            if (parts.isEmpty()) continue

            val last = merged.lastOrNull()
            if (last != null && last.role == role) {
                last.parts.addAll(parts)
            } else {
                merged.add(WireMessage(role, parts.toMutableList()))
            }
        }

        if (merged.isNotEmpty() && merged.first().role != ROLE_USER) {
            merged.add(0, WireMessage(ROLE_USER, mutableListOf(textPart(ASSISTANT_PRELUDE))))
        }
        return merged
    }

    private fun buildParts(turn: ChatTurn): List<JsonObject> {
        val parts = ArrayList<JsonObject>(turn.attachments.size + 1)
        // Never emit an empty text part: the API rejects it as soon as a turn has attachments.
        if (turn.text.isNotBlank()) parts.add(textPart(turn.text))
        for (attachment in turn.attachments) {
            val part = attachmentPart(attachment)
            if (part != null) {
                parts.add(part)
            } else {
                // Unsupported, oversized or unreadable attachment: keep a breadcrumb for the model.
                parts.add(textPart("[attachment: ${attachment.name}]"))
            }
        }
        return parts
    }

    private fun attachmentPart(attachment: Attachment): JsonObject? {
        val mime = attachment.resolvedMime()
        if (isInlineMedia(mime)) return inlineDataPart(attachment, mime)
        if (isReadableTextFile(attachment, mime)) return textFilePart(attachment)
        return null
    }

    private fun isInlineMedia(mime: String): Boolean =
        MediaTypes.isImage(mime) || MediaTypes.isAudio(mime) || MediaTypes.isVideo(mime) ||
            MediaTypes.isPdf(mime)

    private fun inlineDataPart(attachment: Attachment, mime: String): JsonObject? {
        // Gemini accepts roughly 20 MB per request; stay well below with a per-file cap.
        if (knownSize(attachment) !in 1..INLINE_LIMIT) return null
        val data = encodeOrNull(attachment) ?: return null
        return buildJsonObject {
            putJsonObject("inline_data") {
                put("mime_type", mime.lowercase())
                put("data", data)
            }
        }
    }

    private fun textFilePart(attachment: Attachment): JsonObject? {
        val raw = try {
            attachment.bytes()
        } catch (_: Exception) {
            return null
        }
        if (raw.isEmpty() || raw.size >= TEXT_FILE_LIMIT) return null
        val text = raw.decodeToString()
        return if (text.isBlank()) null else textPart(text)
    }

    private fun encodeOrNull(attachment: Attachment): String? = try {
        attachment.base64().takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }

    private fun isReadableTextFile(attachment: Attachment, mime: String): Boolean =
        mime.startsWith("text/", ignoreCase = true) && knownSize(attachment) in 1 until TEXT_FILE_LIMIT

    private fun knownSize(attachment: Attachment): Long {
        if (attachment.sizeBytes > 0L) return attachment.sizeBytes
        return try {
            File(attachment.path).length()
        } catch (_: Exception) {
            0L
        }
    }

    private fun textPart(text: String): JsonObject = buildJsonObject { put("text", text) }

    /** Canonical OpenAI-style `tool_calls` JSON replayed as Gemini `functionCall` parts. */
    private fun functionCallParts(raw: String?): List<JsonObject> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        val array = runCatching { Net.json.parseToJsonElement(text) as? JsonArray }.getOrNull()
            ?: return emptyList()
        val parts = ArrayList<JsonObject>(array.size)
        for (element in array) {
            val call = element as? JsonObject ?: continue
            val fn = call.objectOrNull("function") ?: continue
            val name = fn.strOrNull("name")?.trim().orEmpty()
            if (name.isEmpty()) continue
            val args = runCatching {
                Net.json.parseToJsonElement(fn.strOrNull("arguments").orEmpty().ifBlank { "{}" })
            }.getOrNull()
            val signature = call.strOrNull("thoughtSignature")
            parts.add(
                buildJsonObject {
                    putJsonObject("functionCall") {
                        put("name", name)
                        if (args != null) put("args", args)
                    }
                    if (!signature.isNullOrBlank()) put("thoughtSignature", signature)
                }
            )
        }
        return parts
    }

    private fun functionResponsePart(turn: ChatTurn): JsonObject = buildJsonObject {
        putJsonObject("functionResponse") {
            put("name", turn.toolName ?: UNKNOWN_TOOL)
            putJsonObject("response") {
                put("result", turn.text)
            }
        }
    }

    // ---------------------------------------------------------------- plumbing

    private fun requireBaseUrl(provider: ProviderConfig): String {
        val base = provider.baseUrl.trim()
        if (base.isEmpty()) {
            throw ApiException("The Gemini provider \"${provider.name}\" has no base URL.", 0)
        }
        return base
    }

    private fun normalizeModelId(raw: String): String {
        var id = raw.trim()
        if (id.startsWith(MODELS_PREFIX)) id = id.removePrefix(MODELS_PREFIX)
        if (id.startsWith("/")) id = id.removePrefix("/")
        return id.trim()
    }

    private fun Request.Builder.withGeminiHeaders(provider: ProviderConfig): Request.Builder = apply {
        header("x-goog-api-key", provider.apiKey)
        header("content-type", "application/json")
        for ((name, value) in provider.extraHeaders) {
            if (name.isBlank()) continue
            header(name, value)
        }
    }

    /** Advanced users may merge extra keys into the body root; they win over generated values. */
    private fun mergeExtraBody(target: JsonObjectBuilder, raw: String?) {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return
        val extra = Net.obj(text) ?: return
        for ((key, value) in extra) {
            if (key.isBlank()) continue
            target.put(key, value)
        }
    }

    /** Parses one SSE payload: Gemini normally sends one object, but non-SSE mode yields an array. */
    private fun parsePayload(payload: String): List<JsonObject> {
        val text = payload.trim()
        if (text.isEmpty()) return emptyList()
        return try {
            when (val element = Net.json.parseToJsonElement(text)) {
                is JsonObject -> listOf(element)
                is JsonArray -> element.mapNotNull { it as? JsonObject }
                else -> emptyList()
            }
        } catch (_: Exception) {
            // Keep-alive comments and partial frames are simply ignored.
            emptyList()
        }
    }

    /** Single-shot JSON call (model listing). Uses a bounded timeout so a stalled server can't hang. */
    private suspend fun executeJson(request: Request): String = withContext(Dispatchers.IO) {
        val call = listClient.newCall(request)
        currentCoroutineContext().job.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ApiException(
                        extractError(raw) ?: "HTTP ${response.code}",
                        response.code,
                        raw
                    )
                }
                raw
            }
        } catch (e: IOException) {
            throw ApiException(describeIoError(e), 0)
        }
    }

    private fun describe(e: Exception): String =
        e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName

    /** One Gemini content block after role merging. */
    private class WireMessage(val role: String, val parts: MutableList<JsonObject>)

    private companion object {
        const val MODELS_PATH = "/models?pageSize=1000"
        const val MODELS_PREFIX = "models/"

        const val ROLE_USER = "user"
        const val ROLE_MODEL = "model"
        const val ASSISTANT_PRELUDE = "Continue."
        const val UNKNOWN_TOOL = "web_search"
        const val NO_CONTENT = "Nothing to send: the conversation has no text or supported attachments."

        const val GEMINI_3_PREFIX = "gemini-3"
        const val GEMINI_25_MARKER = "2.5"
        const val LEVEL_LOW = "low"
        const val LEVEL_HIGH = "high"

        const val TEXT_FILE_LIMIT = 100_000L

        /** Inline (base64) payloads are capped at 18 MB per file, just below Gemini's ~20 MB request limit. */
        const val INLINE_LIMIT = 18L * 1024L * 1024L

        /** Model listing is a plain request; give it a deadline because [Net.client] has no read timeout. */
        private val listClient: OkHttpClient by lazy {
            Net.client.newBuilder()
                .readTimeout(60, TimeUnit.SECONDS)
                .callTimeout(120, TimeUnit.SECONDS)
                .build()
        }
    }
}

// ---------------------------------------------------------------- JSON helpers

private fun JsonObject.strOrNull(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.intOrNull(key: String): Int? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

private fun JsonObject.booleanOrNull(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()

private fun JsonObject.objectOrNull(key: String): JsonObject? = this[key] as? JsonObject

private fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray
