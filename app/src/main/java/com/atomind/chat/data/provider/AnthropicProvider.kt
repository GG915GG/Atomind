package com.atomind.chat.data.provider

import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.DsCatalog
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
 * Adapter for Anthropic's Messages API (`POST {base}/messages`, streamed over SSE).
 *
 * Protocol details that drive the shape of this file:
 *  - `max_tokens` is mandatory. With no user-configurable output cap, use the model's documented
 *    maximum from the bundled catalogue (or a safe fallback when the model is unknown). This is a
 *    protocol requirement, not an app preference.
 *  - Extended thinking is a token budget that has to stay strictly below `max_tokens`; levels
 *    without a usable budget (and caps that are too small) simply skip it.
 *  - `temperature` / `top_p` are rejected while thinking is enabled, so both are omitted then.
 *  - The API only accepts alternating user/assistant messages and the history has to open with a
 *    user turn, so consecutive same-role turns are merged and a prelude turn is prepended.
 */
class AnthropicProvider : LlmProvider {

    override val protocolName: String = "Anthropic"

    // ---------------------------------------------------------------- model list

    override suspend fun listModels(provider: ProviderConfig): List<RemoteModelMeta> {
        val base = requireBaseUrl(provider)
        val path = provider.modelsPath?.takeIf { it.isNotBlank() } ?: MODELS_PATH
        val request = try {
            Request.Builder()
                .url(joinUrl(base, path))
                .get()
                .withAnthropicHeaders(provider)
                .build()
        } catch (e: IllegalArgumentException) {
            throw ApiException("Invalid Anthropic endpoint URL: ${e.message}", 0)
        }

        val raw = executeJson(request)
        val root = Net.obj(raw)
            ?: throw ApiException("Anthropic returned an unexpected model list.", 0, raw.take(400))
        val data = root.arrayOrNull("data") ?: return emptyList()

        return buildList(data.size) {
            for (element in data) {
                val item = element as? JsonObject ?: continue
                val id = item.strOrNull("id")?.trim().orEmpty()
                if (id.isEmpty()) continue
                add(
                    RemoteModelMeta(
                        id = id,
                        displayName = item.strOrNull("display_name")
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                    )
                )
            }
        }
    }

    // ---------------------------------------------------------------- completion

    override fun stream(request: ChatRequest): Flow<StreamEvent> = channelFlow {
        val provider = request.provider
        val base = provider.baseUrl.trim()
        if (base.isEmpty()) {
            send(
                StreamEvent.Failed(
                    "The Anthropic provider \"${provider.name}\" has no base URL. " +
                        "Add one in the provider settings."
                )
            )
            return@channelFlow
        }
        if (request.model.id.isBlank()) {
            send(StreamEvent.Failed("No model is selected for the Anthropic provider \"${provider.name}\"."))
            return@channelFlow
        }

        // Reading attachment bytes happens on IO; the flow itself may be collected from the UI.
        val body = try {
            withContext(Dispatchers.IO) { buildChatBody(request) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(StreamEvent.Failed("Could not prepare the Anthropic request: ${describe(e)}"))
            return@channelFlow
        }
        if (body == null) {
            send(StreamEvent.Failed(NO_CONTENT))
            return@channelFlow
        }

        val httpRequest = try {
            Request.Builder()
                .url(joinUrl(base, MESSAGES_PATH))
                .post(Net.body(body))
                .withAnthropicHeaders(provider)
                .build()
        } catch (e: IllegalArgumentException) {
            send(StreamEvent.Failed("Invalid Anthropic endpoint URL: ${e.message}", 0))
            return@channelFlow
        }

        var stopReason: String? = null
        var finished = false
        var failure: StreamEvent.Failed? = null
        val pendingCalls = ArrayList<JsonObject>()
        var currentToolId: String? = null
        var currentToolName: String? = null
        val currentToolJson = StringBuilder()

        try {
            streamSse(httpRequest) { payload ->
                val event = Net.obj(payload) ?: return@streamSse
                when (event.strOrNull("type")) {
                    EVENT_CONTENT_BLOCK_START -> {
                        val block = event.objectOrNull("content_block") ?: return@streamSse
                        if (block.strOrNull("type") == BLOCK_TOOL_USE) {
                            currentToolId = block.strOrNull("id")
                            currentToolName = block.strOrNull("name")
                            currentToolJson.setLength(0)
                        }
                    }

                    EVENT_CONTENT_BLOCK_DELTA -> {
                        val delta = event.objectOrNull("delta") ?: return@streamSse
                        when (delta.strOrNull("type")) {
                            DELTA_TEXT -> delta.strOrNull("text")
                                ?.takeIf { it.isNotEmpty() }
                                ?.let { send(StreamEvent.Text(it)) }

                            DELTA_THINKING -> delta.strOrNull("thinking")
                                ?.takeIf { it.isNotEmpty() }
                                ?.let { send(StreamEvent.Reasoning(it)) }

                            DELTA_INPUT_JSON -> delta.strOrNull("partial_json")
                                ?.let { currentToolJson.append(it) }
                        }
                    }

                    EVENT_CONTENT_BLOCK_STOP -> {
                        val name = currentToolName
                        if (!name.isNullOrBlank()) {
                            pendingCalls.add(
                                buildJsonObject {
                                    put("id", currentToolId ?: "call_${pendingCalls.size}")
                                    putJsonObject("function") {
                                        put("name", name)
                                        put(
                                            "arguments",
                                            currentToolJson.toString().ifBlank { "{}" }
                                        )
                                    }
                                }
                            )
                        }
                        currentToolId = null
                        currentToolName = null
                        currentToolJson.setLength(0)
                    }

                    EVENT_MESSAGE_START -> {
                        val promptTokens = event.objectOrNull("message")
                            ?.objectOrNull("usage")
                            ?.intOrNull("input_tokens")
                        if (promptTokens != null) {
                            send(StreamEvent.TokenUsage(Usage(promptTokens = promptTokens)))
                        }
                    }

                    EVENT_MESSAGE_DELTA -> {
                        val completionTokens = event.objectOrNull("usage")?.intOrNull("output_tokens")
                        if (completionTokens != null) {
                            send(StreamEvent.TokenUsage(Usage(completionTokens = completionTokens)))
                        }
                        event.objectOrNull("delta")?.strOrNull("stop_reason")?.let { stopReason = it }
                    }

                    EVENT_MESSAGE_STOP -> finished = true

                    EVENT_ERROR -> {
                        failure = StreamEvent.Failed(
                            event.objectOrNull("error")?.strOrNull("message")
                                ?: "Anthropic reported an unknown error."
                        )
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

        if (failure == null && !finished && stopReason == null) {
            throw java.io.EOFException("The Anthropic stream ended before message_stop.")
        }
        val reported = failure
        if (reported != null) {
            send(reported)
        } else {
            if (pendingCalls.isNotEmpty()) {
                send(StreamEvent.ToolCalls(JsonArray(pendingCalls.toList()).toString()))
            }
            send(StreamEvent.Finished(stopReason))
        }
    }

    // ---------------------------------------------------------------- request body

    /** Builds the JSON body, or `null` when the conversation carries nothing the API can accept. */
    private fun buildChatBody(request: ChatRequest): String? {
        val messages = buildMessages(request.turns)
        if (messages.isEmpty()) return null

        val maxTokens = resolveMaxTokens(request.provider, request.model)
        val thinkingBudget = thinkingBudget(request.effortId, maxTokens)

        return buildJsonObject {
            put("model", request.model.id.trim())
            put("max_tokens", maxTokens)
            put("stream", true)
            putJsonObject("cache_control") { put("type", "ephemeral") }

            request.systemPrompt?.takeIf { it.isNotBlank() }?.let { put("system", it) }

            putJsonArray("messages") {
                for (message in messages) {
                    addJsonObject {
                        put("role", message.role)
                        putJsonArray("content") {
                            for (part in message.parts) add(part)
                        }
                    }
                }
            }

            if (request.tools.isNotEmpty()) {
                putJsonArray("tools") {
                    for (tool in request.tools) {
                        addJsonObject {
                            put("name", tool.name)
                            put("description", tool.description)
                            runCatching {
                                Net.json.parseToJsonElement(tool.parametersJson)
                            }.getOrNull()?.let { put("input_schema", it) }
                        }
                    }
                }
            }

            if (thinkingBudget != null) {
                putJsonObject("thinking") {
                    put("type", "enabled")
                    put("budget_tokens", thinkingBudget)
                }
            } else {
                // Sampling knobs are ignored (and rejected alongside thinking) — only send them
                // when thinking is off.
                request.temperature?.let { put("temperature", it) }
                request.topP?.let { put("top_p", it) }
            }

            mergeExtraBody(this, request.provider.extraBodyJson)
        }.toString()
    }

    private fun resolveMaxTokens(
        provider: ProviderConfig,
        model: com.atomind.chat.data.model.ModelInfo
    ): Int {
        val configured = model.maxOutputTokens?.takeIf { it > 0 }
        if (configured != null) return configured
        val documentedMaximum = DsCatalog.find(provider, model.id)?.maxTokens
        return documentedMaximum?.takeIf { it > 0 } ?: DEFAULT_MAX_TOKENS
    }

    /** Token budget for extended thinking, or `null` when thinking must stay off. */
    private fun thinkingBudget(effortId: String?, maxTokens: Int): Int? {
        val level = effortId?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        if (level !in THINKING_LEVELS) return null
        // Anthropic wants the budget to leave room for the answer: never above max_tokens - 1024.
        if (maxTokens <= MIN_THINKING_MAX_TOKENS) return null
        val budget = Efforts.anthropicBudget(level)
        if (budget < MIN_THINKING_BUDGET) return null
        val capped = minOf(budget, maxTokens - MIN_THINKING_BUDGET)
        return capped.takeIf { it >= MIN_THINKING_BUDGET }
    }

    /** Drops system turns, merges consecutive same-role turns and forces a user turn first. */
    private fun buildMessages(turns: List<ChatTurn>): List<WireMessage> {
        val merged = ArrayList<WireMessage>()
        for (turn in turns) {
            val role = when (turn.role) {
                Role.USER -> ROLE_USER
                Role.ASSISTANT -> ROLE_ASSISTANT
                // Tool results ride back inside a user message.
                Role.TOOL -> ROLE_USER
                // The system prompt travels in the top-level "system" field.
                Role.SYSTEM -> null
            } ?: continue

            val parts = if (turn.role == Role.TOOL) {
                listOf(toolResultPart(turn))
            } else {
                buildParts(turn) + toolUseParts(turn.toolCalls)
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
        // Never emit an empty text block: the API rejects it as soon as a turn has attachments.
        if (turn.text.isNotBlank()) parts.add(textPart(turn.text))
        for (attachment in turn.attachments) {
            val part = attachmentPart(attachment)
            if (part != null) {
                parts.add(part)
            } else {
                // Unsupported or unreadable attachment: keep a breadcrumb so the model knows it existed.
                parts.add(textPart("[attachment: ${attachment.name}]"))
            }
        }
        return parts
    }

    private fun attachmentPart(attachment: Attachment): JsonObject? {
        val mime = attachment.resolvedMime()
        return when {
            MediaTypes.isImage(mime) -> imagePart(attachment, mime)
            MediaTypes.isPdf(mime) -> documentPart(attachment)
            isReadableTextFile(attachment, mime) -> textFilePart(attachment)
            else -> null
        }
    }

    private fun imagePart(attachment: Attachment, mime: String): JsonObject? {
        val mediaType = mime.lowercase()
        if (mediaType !in SUPPORTED_IMAGE_TYPES) return null
        val data = encodeOrNull(attachment) ?: return null
        return buildJsonObject {
            put("type", "image")
            putJsonObject("source") {
                put("type", "base64")
                put("media_type", mediaType)
                put("data", data)
            }
        }
    }

    private fun documentPart(attachment: Attachment): JsonObject? {
        val data = encodeOrNull(attachment) ?: return null
        return buildJsonObject {
            put("type", "document")
            putJsonObject("source") {
                put("type", "base64")
                put("media_type", MediaTypes.PDF)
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

    private fun textPart(text: String): JsonObject = buildJsonObject {
        put("type", "text")
        put("text", text)
    }

    /** Canonical OpenAI-style `tool_calls` JSON replayed as Anthropic `tool_use` blocks. */
    private fun toolUseParts(raw: String?): List<JsonObject> {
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
            val id = call.strOrNull("id")?.trim().takeUnless { it.isNullOrEmpty() } ?: name
            val input = runCatching {
                Net.json.parseToJsonElement(fn.strOrNull("arguments").orEmpty().ifBlank { "{}" })
            }.getOrNull()
            parts.add(
                buildJsonObject {
                    put("type", "tool_use")
                    put("id", id)
                    put("name", name)
                    if (input != null) put("input", input)
                }
            )
        }
        return parts
    }

    private fun toolResultPart(turn: ChatTurn): JsonObject = buildJsonObject {
        put("type", "tool_result")
        put("tool_use_id", turn.toolCallId ?: UNKNOWN_TOOL_CALL)
        put("content", turn.text)
    }

    // ---------------------------------------------------------------- plumbing

    private fun requireBaseUrl(provider: ProviderConfig): String {
        val base = provider.baseUrl.trim()
        if (base.isEmpty()) {
            throw ApiException("The Anthropic provider \"${provider.name}\" has no base URL.", 0)
        }
        return base
    }

    private fun Request.Builder.withAnthropicHeaders(provider: ProviderConfig): Request.Builder = apply {
        header("x-api-key", provider.apiKey)
        header("anthropic-version", ANTHROPIC_VERSION)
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

    /** One Anthropic message after role merging. */
    private class WireMessage(val role: String, val parts: MutableList<JsonObject>)

    private companion object {
        const val ANTHROPIC_VERSION = "2023-06-01"
        const val MODELS_PATH = "/models?limit=1000"
        const val MESSAGES_PATH = "/messages"
        const val DEFAULT_MAX_TOKENS = 32_000

        /** Anthropic requires 1024 <= budget_tokens < max_tokens. */
        const val MIN_THINKING_BUDGET = 1_024
        const val MIN_THINKING_MAX_TOKENS = 2_048

        const val TEXT_FILE_LIMIT = 100_000L
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"
        const val ASSISTANT_PRELUDE = "Continue."
        const val NO_CONTENT = "Nothing to send: the conversation has no text or supported attachments."

        const val EVENT_CONTENT_BLOCK_DELTA = "content_block_delta"
        const val EVENT_MESSAGE_START = "message_start"
        const val EVENT_MESSAGE_DELTA = "message_delta"
        const val EVENT_MESSAGE_STOP = "message_stop"
        const val EVENT_ERROR = "error"
        const val DELTA_TEXT = "text_delta"
        const val DELTA_THINKING = "thinking_delta"
        const val DELTA_INPUT_JSON = "input_json_delta"
        const val EVENT_CONTENT_BLOCK_START = "content_block_start"
        const val EVENT_CONTENT_BLOCK_STOP = "content_block_stop"
        const val BLOCK_TOOL_USE = "tool_use"
        const val UNKNOWN_TOOL_CALL = "call_0"

        val THINKING_LEVELS = setOf(
            Efforts.LOW,
            Efforts.MEDIUM,
            Efforts.HIGH,
            Efforts.XHIGH,
            Efforts.MAX
        )

        val SUPPORTED_IMAGE_TYPES = setOf(
            MediaTypes.IMAGE_JPEG,
            MediaTypes.IMAGE_PNG,
            MediaTypes.IMAGE_GIF,
            MediaTypes.IMAGE_WEBP
        )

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

private fun JsonObject.objectOrNull(key: String): JsonObject? = this[key] as? JsonObject

private fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray
