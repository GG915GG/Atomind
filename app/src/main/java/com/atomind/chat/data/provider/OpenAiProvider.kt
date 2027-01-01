package com.atomind.chat.data.provider

import com.atomind.chat.data.model.Efforts
import com.atomind.chat.data.model.MediaTypes
import com.atomind.chat.data.model.ProviderConfig
import com.atomind.chat.data.model.RemoteModelMeta
import com.atomind.chat.data.model.Role
import com.atomind.chat.data.model.Usage
import com.atomind.chat.data.files.VideoFrameExtractor
import com.atomind.chat.data.net.ApiException
import com.atomind.chat.data.net.Net
import com.atomind.chat.data.net.extractError
import com.atomind.chat.data.net.strOrNull
import com.atomind.chat.data.net.streamSse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import java.io.File
import java.util.Locale

/**
 * Adapter for the OpenAI wire formats: `/chat/completions` (ubiquitous — OpenRouter, DeepSeek,
 * Moonshot, Zhipu, SiliconFlow, Groq, Ollama, vLLM, LM Studio…) and `/responses` (OpenAI native).
 */
class OpenAiProvider(private val responsesApi: Boolean = false) : LlmProvider {

    override val protocolName: String = if (responsesApi) "OpenAI Responses" else "OpenAI Chat Completions"

    private fun headers(provider: ProviderConfig): Map<String, String> {
        val base = linkedMapOf(
            "Content-Type" to "application/json",
            "Accept" to "text/event-stream"
        )
        if (provider.apiKey.isNotBlank()) base["Authorization"] = "Bearer ${provider.apiKey}"
        base.putAll(provider.extraHeaders)
        return base
    }

    private fun requestBuilder(provider: ProviderConfig, url: String): Request.Builder {
        val b = Request.Builder().url(url)
        headers(provider).forEach { (k, v) -> b.header(k, v) }
        return b
    }

    override suspend fun listModels(provider: ProviderConfig): List<RemoteModelMeta> {
        val path = provider.modelsPath?.takeIf { it.isNotBlank() } ?: "/models"
        val url = joinUrl(provider.baseUrl, path)
        val req = requestBuilder(provider, url).get().build()
        val raw = try {
            Net.client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw ApiException(extractError(text) ?: "HTTP ${resp.code}", resp.code, text)
                }
                text
            }
        } catch (e: java.io.IOException) {
            throw ApiException(com.atomind.chat.data.net.describeIoError(e), 0)
        }

        val root = Net.obj(raw) ?: throw ApiException("Unexpected model list payload", 0, raw.take(400))
        val data = root["data"]?.let { if (it is JsonArray) it else null }
            ?: root["models"]?.let { if (it is JsonArray) it else null }
            ?: throw ApiException("Model list has no data array", 0, raw.take(300))

        return data.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o["id"]?.jsonPrimitive?.contentOrNull
                ?: o["name"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            if (id.isBlank()) return@mapNotNull null

            val architecture = o["architecture"] as? JsonObject
            val modalities = architecture?.get("input_modalities")?.let { m ->
                if (m is JsonArray) parseModalities(m.mapNotNull { it.jsonPrimitive.contentOrNull }) else null
            }
            val supportedParams = (o["supported_parameters"] as? JsonArray)?.mapNotNull {
                it.jsonPrimitive.contentOrNull
            }?.toSet()
            val context = (o["context_length"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                ?: (o["top_provider"] as? JsonObject)?.get("context_length")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                ?: (o["context_window"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            val maxOutput = (o["max_output_tokens"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                ?: (o["max_completion_tokens"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                ?: (o["top_provider"] as? JsonObject)?.get("max_completion_tokens")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                ?: (o["max_tokens"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

            RemoteModelMeta(
                id = id,
                displayName = o["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != id },
                inputModalities = modalities,
                supportedParameters = supportedParams?.takeIf { it.isNotEmpty() },
                contextWindow = context,
                description = o["description"]?.jsonPrimitive?.contentOrNull,
                maxOutputTokens = maxOutput?.takeIf { it > 0 }
            )
        }
    }

    private fun parseModalities(values: List<String>): Set<com.atomind.chat.data.model.InputModality> {
        val out = mutableSetOf<com.atomind.chat.data.model.InputModality>()
        values.forEach { v ->
            when (v.lowercase()) {
                "text" -> out += com.atomind.chat.data.model.InputModality.TEXT
                "image" -> out += com.atomind.chat.data.model.InputModality.IMAGE
                "audio" -> out += com.atomind.chat.data.model.InputModality.AUDIO
                "file", "pdf" -> out += com.atomind.chat.data.model.InputModality.PDF
                "video" -> out += com.atomind.chat.data.model.InputModality.VIDEO
            }
        }
        return out
    }

    override fun stream(request: ChatRequest): Flow<StreamEvent> = channelFlow {
        val provider = request.provider
        val model = request.model
        val url = joinUrl(provider.baseUrl, if (responsesApi) "/responses" else "/chat/completions")
        val payload = try {
            // Attachment bytes and video frame extraction do disk/decoder work: keep them off the UI thread.
            withContext(Dispatchers.IO) {
                if (responsesApi) buildResponsesBody(request) else buildChatBody(request)
            }
        } catch (e: Exception) {
            send(StreamEvent.Failed("Could not build request: ${e.message}"))
            return@channelFlow
        }

        val req = requestBuilder(provider, url).post(Net.body(payload)).build()

        try {
            if (responsesApi) {
                var usage: Usage? = null
                var finish: String? = null
                var terminal = false
                // Streamed Responses-API function_call items, keyed by output item id (or index).
                val functionCalls = LinkedHashMap<String, ResponseFunctionCall>()
                val indexKeys = HashMap<String, String>()

                fun outputIndex(o: JsonObject): String? = o.strOrNull("output_index")

                fun keyFor(item: JsonObject?, itemId: String?, index: String?): String? {
                    item?.strOrNull("id")?.takeIf { it.isNotBlank() }?.let { return it }
                    itemId?.takeIf { it.isNotBlank() }?.let { id ->
                        if (functionCalls.containsKey(id)) return id
                        if (index != null) indexKeys[index]?.let { return it }
                        return id
                    }
                    if (index != null) indexKeys[index]?.let { return it }
                    return index?.let { "idx_$it" }
                }

                fun ensureCall(key: String, callId: String?, name: String?): ResponseFunctionCall {
                    val existing = functionCalls[key]
                    if (existing != null) {
                        if (!callId.isNullOrBlank()) existing.callId = callId
                        if (!name.isNullOrBlank()) existing.name = name
                        return existing
                    }
                    val created = ResponseFunctionCall(
                        callId = callId?.takeIf { it.isNotBlank() } ?: "call_${functionCalls.size}",
                        name = name.orEmpty()
                    )
                    functionCalls[key] = created
                    return created
                }

                fun ingestFunctionCall(item: JsonObject, index: String?, overrideArguments: Boolean) {
                    val itemId = item.strOrNull("id")
                    val key = keyFor(item, itemId, index) ?: return
                    if (index != null) indexKeys[index] = key
                    val call = ensureCall(
                        key = key,
                        callId = item.strOrNull("call_id")?.takeIf { it.isNotBlank() } ?: itemId,
                        name = item.strOrNull("name")
                    )
                    val args = item.strOrNull("arguments")
                    if (!args.isNullOrBlank() && args != "{}" && (overrideArguments || call.arguments.isEmpty())) {
                        call.arguments.setLength(0)
                        call.arguments.append(args)
                    }
                }

                streamSse(req) { data ->
                    val o = Net.obj(data) ?: return@streamSse
                    when (o.strOrNull("type")) {
                        "response.output_text.delta" -> {
                            val d = o.strOrNull("delta")
                            if (!d.isNullOrEmpty()) {
                                send(StreamEvent.Text(d))
                            }
                        }

                        "response.reasoning_summary_text.delta", "response.reasoning_text.delta" -> {
                            val d = o.strOrNull("delta")
                            if (!d.isNullOrEmpty()) send(StreamEvent.Reasoning(d))
                        }

                        "response.output_item.added" -> {
                            val item = o["item"] as? JsonObject ?: return@streamSse
                            if (item.strOrNull("type") == "function_call") {
                                ingestFunctionCall(item, outputIndex(o), overrideArguments = false)
                            }
                        }

                        "response.function_call_arguments.delta" -> {
                            val index = outputIndex(o)
                            val itemId = o.strOrNull("item_id")
                            val key = keyFor(null, itemId, index) ?: return@streamSse
                            if (index != null) indexKeys[index] = key
                            // item_id is the output item's id, not the call_id: never overwrite a
                            // call_id already captured from output_item.added.
                            val call = functionCalls[key] ?: ensureCall(key, itemId, null)
                            o.strOrNull("delta")?.let { call.arguments.append(it) }
                        }

                        "response.function_call_arguments.done" -> {
                            val index = outputIndex(o)
                            val itemId = o.strOrNull("item_id")
                            val key = keyFor(null, itemId, index) ?: return@streamSse
                            if (index != null) indexKeys[index] = key
                            val call = functionCalls[key] ?: ensureCall(key, itemId, null)
                            o.strOrNull("arguments")?.takeIf { it.isNotBlank() }?.let { finalArgs ->
                                call.arguments.setLength(0)
                                call.arguments.append(finalArgs)
                            }
                        }

                        "response.output_item.done" -> {
                            val item = o["item"] as? JsonObject ?: return@streamSse
                            if (item.strOrNull("type") == "function_call") {
                                ingestFunctionCall(item, outputIndex(o), overrideArguments = false)
                            }
                        }

                        "response.completed", "response.incomplete" -> {
                            val resp = o["response"] as? JsonObject
                            // Some gateways only include the completed function_call items here.
                            (resp?.get("output") as? JsonArray)?.forEachIndexed { index, el ->
                                val item = el as? JsonObject ?: return@forEachIndexed
                                if (item.strOrNull("type") == "function_call") {
                                    val itemId = item.strOrNull("id")
                                    val key = keyFor(item, itemId, index.toString())
                                    // Match a streamed item by its id even when output_index differs
                                    // from the array position in the completed payload.
                                    if (itemId != null && functionCalls.containsKey(itemId)) {
                                        val call = ensureCall(itemId, item.strOrNull("call_id"), item.strOrNull("name"))
                                        val args = item.strOrNull("arguments")
                                        if (args != null && call.arguments.isEmpty()) {
                                            call.arguments.append(args)
                                        }
                                    } else {
                                        ingestFunctionCall(item, index.toString(), overrideArguments = false)
                                    }
                                    if (key != null) indexKeys[index.toString()] = key
                                }
                            }
                            val u = resp?.get("usage") as? JsonObject
                            if (u != null) {
                                usage = Usage(
                                    promptTokens = u["input_tokens"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                                    completionTokens = u["output_tokens"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                                    totalTokens = u["total_tokens"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                                )
                            }
                            val status = resp?.strOrNull("status")
                            if (status == "incomplete") finish = "incomplete"
                            if (o.strOrNull("type") == "response.incomplete" && finish == null) {
                                finish = "incomplete"
                            }
                            terminal = true
                        }

                        "response.failed" -> {
                            val msg = (o["response"] as? JsonObject)?.get("error")?.let { e ->
                                (e as? JsonObject)?.strOrNull("message")
                            } ?: "The provider rejected the request"
                            throw ApiException(msg, 400)
                        }

                        "error" -> {
                            val msg = (o["error"] as? JsonObject)?.strOrNull("message")
                                ?: o.strOrNull("message") ?: "Stream error"
                            throw ApiException(msg, 400)
                        }
                    }
                }
                if (!terminal) {
                    throw java.io.EOFException("The responses stream ended before response.completed.")
                }
                val emittedCalls = functionCalls.values.filter { it.name.isNotBlank() }
                if (emittedCalls.isNotEmpty()) {
                    val calls = buildJsonArray {
                        emittedCalls.forEachIndexed { index, call ->
                            addJsonObject {
                                put("id", call.callId.ifBlank { "call_$index" })
                                put("type", "function")
                                putJsonObject("function") {
                                    put("name", call.name)
                                    put("arguments", normalizeToolArguments(call.arguments.toString()))
                                }
                            }
                        }
                    }
                    send(StreamEvent.ToolCalls(calls.toString()))
                }
                usage?.let { send(StreamEvent.TokenUsage(it)) }
                send(StreamEvent.Finished(finish))
            } else {
                var usage: Usage? = null
                var finish: String? = null
                var toolCallsJson: String? = null
                var citationsJson: String? = null
                val callIds = LinkedHashMap<Int, String>()
                val callNames = LinkedHashMap<Int, String>()
                val callArgs = LinkedHashMap<Int, StringBuilder>()
                val sse = streamSse(req) { data ->
                    val o = Net.obj(data) ?: return@streamSse
                    o["error"]?.let { err ->
                        val msg = (err as? JsonObject)?.strOrNull("message")
                            ?: (err as? JsonPrimitive)?.contentOrNull
                            ?: "Stream error"
                        throw ApiException(msg, 400)
                    }
                    val choices = (o["choices"] as? JsonArray)?.takeIf { it.isNotEmpty() } ?: return@streamSse
                    val choice = choices[0] as? JsonObject ?: return@streamSse
                    (choice["server_tool_event"] as? JsonObject)?.let { ev ->
                        val kind = ev.strOrNull("type")
                        val call = ev["call"] as? JsonObject
                        val action = call?.get("action") as? JsonObject
                        when (kind) {
                            "call_started" -> {
                                val label = when (action?.strOrNull("type")) {
                                    "search" -> (action["queries"] as? JsonArray)
                                        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                                        ?.joinToString(" / ")
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let { "search:$it" } ?: "search:"

                                    "open_page", "read_link" -> "page:"
                                    "find_in_page" -> "find:"
                                    else -> null
                                }
                                label?.let { send(StreamEvent.ToolStatus(it)) }
                            }

                            "call_completed" -> send(StreamEvent.ToolStatus(""))
                        }
                    }
                    val delta = choice["delta"] as? JsonObject
                    if (delta != null) {
                        val text = delta["content"]
                        when (text) {
                            is JsonPrimitive -> if (!text.contentOrNull.isNullOrEmpty()) {
                                send(StreamEvent.Text(text.contentOrNull!!))
                            }

                            is JsonArray -> text.forEach { part ->
                                val p = part as? JsonObject ?: return@forEach
                                val t = p.strOrNull("text")
                                if (!t.isNullOrEmpty()) send(StreamEvent.Text(t))
                            }

                            else -> Unit
                        }
                        val reasoning = delta["reasoning_content"] ?: delta["reasoning"]
                        emitReasoning(reasoning)?.let { send(StreamEvent.Reasoning(it)) }
                        (delta["server_tool_calls"] as? JsonArray)?.let { toolCallsJson = it.toString() }
                        (delta["annotations"] as? JsonArray)?.let { citationsJson = it.toString() }
                        (delta["tool_calls"] as? JsonArray)?.forEach { part ->
                            val call = part as? JsonObject ?: return@forEach
                            val index = call["index"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: callIds.size
                            call.strOrNull("id")?.takeIf { it.isNotBlank() }?.let { callIds[index] = it }
                            (call["function"] as? JsonObject)?.let { fn ->
                                fn.strOrNull("name")?.takeIf { it.isNotBlank() }?.let { callNames[index] = it }
                                fn.strOrNull("arguments")?.let { chunk ->
                                    callArgs.getOrPut(index) { StringBuilder() }.append(chunk)
                                }
                            }
                        }
                    }
                    choice.strOrNull("finish_reason")?.let { finish = it }
                    (o["usage"] as? JsonObject)?.let { u ->
                        usage = Usage(
                            promptTokens = u["prompt_tokens"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                            completionTokens = u["completion_tokens"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                            totalTokens = u["total_tokens"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                        )
                    }
                }
                if (callNames.isNotEmpty()) {
                    val calls = buildJsonArray {
                        callNames.keys.sorted().forEach { index ->
                            addJsonObject {
                                put("id", callIds[index] ?: "call_$index")
                                put("type", "function")
                                putJsonObject("function") {
                                    put("name", callNames[index].orEmpty())
                                    put("arguments", normalizeToolArguments(callArgs[index]?.toString()))
                                }
                            }
                        }
                    }
                    send(StreamEvent.ToolCalls(calls.toString()))
                }
                if (toolCallsJson != null || citationsJson != null) {
                    send(StreamEvent.SearchArtifacts(toolCallsJson, citationsJson))
                }
                if (finish == null && !sse.sawDone) {
                    throw java.io.EOFException("The chat stream ended before completion.")
                }
                usage?.let { send(StreamEvent.TokenUsage(it)) }
                send(StreamEvent.Finished(finish))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw e
        }
    }

    /** `reasoning` shows up as a string, or as `[{type:"reasoning.text", text:"…"}]` on OpenRouter. */
    private fun emitReasoning(el: kotlinx.serialization.json.JsonElement?): String? {
        return when (el) {
            null -> null
            is JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotEmpty() }
            is JsonArray -> buildString {
                el.forEach { part ->
                    val p = part as? JsonObject ?: return@forEach
                    val t = p.strOrNull("text") ?: p.strOrNull("summary") ?: return@forEach
                    append(t)
                }
            }.takeIf { it.isNotEmpty() }

            else -> null
        }
    }

    private fun effortValue(model: com.atomind.chat.data.model.ModelInfo, effort: String?): String? {
        if (effort.isNullOrBlank() || effort == Efforts.NONE) return null
        val custom = model.effortApiValues[effort]
            ?: model.effortApiValues.entries
                .firstOrNull { it.key.equals(effort, ignoreCase = true) }?.value
        if (!custom.isNullOrBlank()) return custom
        return when (effort) {
            Efforts.MINIMAL -> "minimal"
            Efforts.LOW -> "low"
            Efforts.MEDIUM -> "medium"
            Efforts.HIGH -> "high"
            Efforts.XHIGH -> "xhigh"
            Efforts.MAX -> "max"
            else -> effort.takeIf { it.isNotBlank() }
        }
    }

    private fun usesDeepSeekWebTools(request: ChatRequest): Boolean =
        request.provider.baseUrl.contains("api.deepseek.com") &&
            request.model.id.startsWith("deepseek-flash")

    private fun buildChatBody(request: ChatRequest): String {
        val provider = request.provider
        val model = request.model
        val body = buildJsonObject {
            put("model", model.id)
            put("stream", true)
            putJsonObject("stream_options") { put("include_usage", true) }

            put("messages", chatMessages(request))

            // llama.cpp / Qwen expose thinking as a chat-template switch, not as an effort level.
            val qwenStyle = model.id.contains("qwen", ignoreCase = true) ||
                provider.baseUrl.contains("127.0.0.1") || provider.baseUrl.contains("localhost")
            if (qwenStyle) {
                putJsonObject("chat_template_kwargs") {
                    put("enable_thinking", request.effortId != Efforts.NONE)
                }
            } else {
                effortValue(model, request.effortId)?.let { put("reasoning_effort", it) }
            }
            if (request.effortId == Efforts.NONE) {
                // "Off" still has to be explicit: DeepSeek thinks by default and OpenRouter
                // enables reasoning unless told otherwise.
                when {
                    provider.baseUrl.contains("api.deepseek.com") ->
                        putJsonObject("thinking") { put("type", "disabled") }

                    provider.baseUrl.contains("openrouter.ai") ->
                        putJsonObject("reasoning") { put("enabled", false) }
                }
            }
            val serverTools = request.webSearch && usesDeepSeekWebTools(request) && request.tools.isEmpty()
            if (serverTools || request.tools.isNotEmpty()) {
                putJsonArray("tools") {
                    if (serverTools) {
                        // DeepSeek executes these server-side; the client only shows progress and sources.
                        // Only used in plain chat with no client tool loop: mixing server web tools with
                        // function tools would drop the client tool calls (both share the top-level tools).
                        addJsonObject { put("type", "deepseek_web_search") }
                        addJsonObject { put("type", "deepseek_read_url") }
                    }
                    request.tools.forEach { tool ->
                        addJsonObject {
                            put("type", "function")
                            putJsonObject("function") {
                                put("name", tool.name)
                                put("description", tool.description)
                                runCatching { Net.json.parseToJsonElement(tool.parametersJson) }
                                    .getOrNull()?.let { put("parameters", it) }
                            }
                        }
                    }
                }
            }
            request.temperature?.let { put("temperature", it) }
            request.topP?.let { put("top_p", it) }
            model.maxOutputTokens?.takeIf { it > 0 }?.let { put("max_tokens", it) }
        }
        val merged = mergeExtraBody(body, provider)
        android.util.Log.d("AtomindReq", "chat body: ${merged.take(1024)}")
        return merged
    }

    private fun buildResponsesBody(request: ChatRequest): String {
        val provider = request.provider
        val model = request.model
        val body = buildJsonObject {
            put("model", model.id)
            put("stream", true)
            if (!request.systemPrompt.isNullOrBlank()) put("instructions", request.systemPrompt)

            putJsonArray("input") {
                request.turns.forEach { turn ->
                    if (turn.role == Role.SYSTEM) return@forEach
                    if (turn.role == Role.TOOL) {
                        addJsonObject {
                            put("type", "function_call_output")
                            put("call_id", turn.toolCallId?.takeIf { it.isNotBlank() } ?: "call_0")
                            put("output", turn.text)
                        }
                        return@forEach
                    }
                    val hasMedia = turn.attachments.any { MediaTypes.isImage(it.resolvedMime()) }
                    if (turn.role == Role.ASSISTANT && !turn.toolCalls.isNullOrBlank()) {
                        if (turn.text.isNotBlank()) {
                            addJsonObject {
                                put("role", "assistant")
                                put("content", turn.text)
                            }
                        }
                        (runCatching { Net.json.parseToJsonElement(turn.toolCalls!!) }.getOrNull() as? JsonArray)
                            ?.forEach { el ->
                                val call = el as? JsonObject ?: return@forEach
                                val fn = call["function"] as? JsonObject
                                addJsonObject {
                                    put("type", "function_call")
                                    put("call_id", call.strOrNull("id")?.takeIf { it.isNotBlank() } ?: "call_0")
                                    put("name", fn?.strOrNull("name").orEmpty())
                                    put("arguments", normalizeToolArguments(fn?.strOrNull("arguments")))
                                }
                            }
                        return@forEach
                    }
                    addJsonObject {
                        put("role", if (turn.role == Role.USER) "user" else "assistant")
                        if (turn.role == Role.USER && hasMedia) {
                            putJsonArray("content") {
                                if (turn.text.isNotBlank()) {
                                    addJsonObject {
                                        put("type", "input_text")
                                        put("text", turn.text)
                                    }
                                }
                                turn.attachments.filter { MediaTypes.isImage(it.resolvedMime()) }.forEach { a ->
                                    addJsonObject {
                                        put("type", "input_image")
                                        put("image_url", dataUrl(a))
                                    }
                                }
                            }
                        } else {
                            put("content", turn.text)
                        }
                    }
                }
            }

            if (request.tools.isNotEmpty()) {
                putJsonArray("tools") {
                    request.tools.forEach { spec ->
                        addJsonObject {
                            put("type", "function")
                            put("name", spec.name)
                            put("description", spec.description)
                            runCatching { Net.json.parseToJsonElement(spec.parametersJson) }
                                .getOrNull()?.let { put("parameters", it) }
                        }
                    }
                }
            }

            effortValue(model, request.effortId)?.let { putJsonObject("reasoning") { put("effort", it) } }
            request.temperature?.let { put("temperature", it) }
            request.topP?.let { put("top_p", it) }
            model.maxOutputTokens?.takeIf { it > 0 }?.let { put("max_output_tokens", it) }
        }
        return mergeExtraBody(body, provider)
    }

    private fun chatMessages(request: ChatRequest): JsonArray = buildJsonArray {
        val provider = request.provider
        if (!request.systemPrompt.isNullOrBlank() || request.systemImages.isNotEmpty()) {
            addJsonObject {
                put("role", "system")
                if (request.systemImages.isEmpty()) {
                    put("content", request.systemPrompt.orEmpty())
                } else {
                    put("content", buildJsonArray {
                        if (!request.systemPrompt.isNullOrBlank()) addJsonObject {
                            put("type", "text")
                            put("text", request.systemPrompt)
                        }
                        request.systemImages.forEach { image ->
                            if (MediaTypes.isImage(image.resolvedMime())) addJsonObject {
                                put("type", "image_url")
                                putJsonObject("image_url") {
                                    put("url", dataUrl(image))
                                    put("detail", "auto")
                                }
                            }
                        }
                    })
                }
            }
        }
        request.turns.forEach { turn ->
            if (turn.role == Role.SYSTEM) return@forEach
            if (turn.role == Role.TOOL) {
                addJsonObject {
                    put("role", "tool")
                    put("tool_call_id", turn.toolCallId.orEmpty())
                    put("content", turn.text)
                }
                return@forEach
            }
                    addJsonObject {
                        put("role", if (turn.role == Role.USER) "user" else "assistant")
                        val parts = chatContentParts(turn, provider)
                        if (parts == null) {
                    put("content", turn.text)
                } else {
                    put("content", parts)
                }
                turn.serverToolCalls?.takeIf { it.isNotBlank() }?.let { raw ->
                    runCatching { Net.json.parseToJsonElement(raw) }.getOrNull()?.let { put("server_tool_calls", it) }
                }
                turn.toolCalls?.takeIf { it.isNotBlank() }?.let { raw ->
                    normalizeToolCallsArray(raw)?.let { put("tool_calls", it) }
                }
            }
        }
    }

    /** Returns a parts array when the turn carries attachments, otherwise null (plain string). */
    private fun chatContentParts(turn: ChatTurn, provider: ProviderConfig): JsonArray? {
        if (turn.attachments.isEmpty()) return null
        val parts = mutableListOf<JsonObject>()
        if (turn.text.isNotBlank()) {
            parts += buildJsonObject {
                put("type", "text")
                put("text", turn.text)
            }
        }
        turn.attachments.forEach { a ->
            val mime = a.resolvedMime()
            when {
                MediaTypes.isImage(mime) -> parts += buildJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") {
                        put("url", dataUrl(a))
                        put("detail", "auto")
                    }
                }

                MediaTypes.isAudio(mime) -> {
                    if (isWorkBuddyOrLocalGateway(provider)) {
                        // WorkBuddy gateway rejects type:"input_audio" with 11101, but its native
                        // multimodal stack reads audio sent as an image_url data URL (reports
                        // prompt_tokens_details.audio_tokens and describes the sound accurately).
                        parts += buildJsonObject {
                            put("type", "image_url")
                            putJsonObject("image_url") {
                                put("url", dataUrl(a))
                                put("detail", "auto")
                            }
                        }
                    } else {
                        parts += buildJsonObject {
                            put("type", "input_audio")
                            putJsonObject("input_audio") {
                                put("data", a.base64())
                                put("format", audioFormat(mime, a.name))
                            }
                        }
                    }
                }

                MediaTypes.isVideo(mime) -> {
                    // WorkBuddy returns 11133 for both video_url and image_url(data:video/mp4),
                    // so no vendor-native video part is portable across OpenAI-compatible
                    // gateways. Extract evenly-spaced keyframes and send them as ordinary
                    // image_url parts so every vision-capable model can actually see the clip.
                    parts += videoParts(a)
                }

                mime.startsWith("text/") && a.sizeBytes < 100_000 -> parts += buildJsonObject {
                    put("type", "text")
                    put("text", "[${a.name}]\n" + runCatching {
                        String(a.bytes(), Charsets.UTF_8)
                    }.getOrDefault(""))
                }

                else -> parts += buildJsonObject {
                    put("type", "text")
                    put("text", "[attachment: ${a.name}]")
                }
            }
        }
        return if (parts.isEmpty()) null else JsonArray(parts)
    }

    /**
     * True when [provider] is the local WorkBuddy/Gemini gateway (18090/8787) or a WorkBuddy
     * endpoint. Those reject `input_audio` (11101) and `video_url` (11133) but accept audio data
     * URLs as `image_url`.
     */
    private fun isWorkBuddyOrLocalGateway(provider: ProviderConfig): Boolean {
        val base = provider.baseUrl.lowercase(Locale.ROOT)
        if (base.contains("127.0.0.1:18090") || base.contains("127.0.0.1:8787") ||
            base.contains("localhost:18090") || base.contains("localhost:8787") ||
            base.contains("workbuddy")
        ) return true
        val preset = (provider.presetId ?: "").lowercase(Locale.ROOT)
        val name = provider.name.lowercase(Locale.ROOT)
        return preset.contains("workbuddy") || name.contains("workbuddy")
    }

    /** Wire `format` value for OpenAI `input_audio` (wav/mp3/m4a/ogg/flac), never hardcoded. */
    private fun audioFormat(mime: String, name: String): String {
        val m = mime.lowercase(Locale.ROOT)
        val ext = MediaTypes.safeExtension(name)
        return when {
            m.contains("wav") || ext == "wav" -> "wav"
            m.contains("mpeg") || m.contains("mp3") || ext == "mp3" -> "mp3"
            m.contains("mp4") || m.contains("m4a") || ext == "m4a" || ext == "mp4" -> "m4a"
            m.contains("ogg") || m.contains("opus") || ext == "ogg" || ext == "oga" || ext == "opus" -> "ogg"
            m.contains("flac") || ext == "flac" -> "flac"
            ext.isNotBlank() -> ext
            else -> "mp3"
        }
    }

    /**
     * Converts one video attachment into a text breadcrumb plus up to 6 JPEG keyframes as
     * `image_url` parts. Falls back to [Attachment.thumbnailPath] (or a placeholder) if the
     * decoder cannot read the clip, so a broken file never aborts the whole request.
     */
    private fun videoParts(a: com.atomind.chat.data.model.Attachment): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        val file = runCatching { File(a.path) }.getOrNull()
        val extraction = if (file != null && file.exists() && file.canRead()) {
            runCatching { VideoFrameExtractor.extract(file, maxFrames = 6, maxEdge = 1024, quality = 82) }
                .getOrNull()
        } else null
        val frames = extraction?.frames.orEmpty()
        val durationSec = ((extraction?.probe?.durationMs ?: a.durationMs).coerceAtLeast(0L)) / 1000.0
        val durationText = if (durationSec > 0.0) String.format(Locale.US, "%.1f", durationSec) else "?"
        if (frames.isNotEmpty()) {
            out += buildJsonObject {
                put("type", "text")
                put("text", "[video: ${a.name}, ${durationText}s, extracted ${frames.size} frames]")
            }
            frames.forEach { frame ->
                val b64 = android.util.Base64.encodeToString(frame.bytes, android.util.Base64.NO_WRAP)
                out += buildJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") {
                        put("url", "data:image/jpeg;base64,$b64")
                        put("detail", "auto")
                    }
                }
            }
            return out
        }
        // Fallback: poster thumbnail when available, otherwise a readable placeholder.
        val thumb = a.thumbnailPath?.let { runCatching { File(it) }.getOrNull() }
        if (thumb != null && thumb.exists() && thumb.canRead() && thumb.length() > 0L) {
            val bytes = runCatching { thumb.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                out += buildJsonObject {
                    put("type", "text")
                    put("text", "[video: ${a.name}, ${durationText}s, thumbnail only]")
                }
                out += buildJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") {
                        put("url", "data:image/jpeg;base64,$b64")
                        put("detail", "auto")
                    }
                }
                return out
            }
        }
        out += buildJsonObject {
            put("type", "text")
            put("text", "[attachment: ${a.name}]")
        }
        return out
    }

    /**
     * Upstreams reject an assistant tool_call whose `function.arguments` is empty, null or not a
     * JSON object string (11133 on WorkBuddy). Normalize anything unusable to "{}".
     */
    private fun normalizeToolArguments(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return "{}"
        return if (runCatching { Net.json.parseToJsonElement(trimmed) }.isSuccess) trimmed else "{}"
    }

    /** Rewrites every assistant tool_call's `function.arguments` to a valid JSON string. */
    private fun normalizeToolCallsArray(raw: String): JsonElement? {
        val parsed = runCatching { Net.json.parseToJsonElement(raw) }.getOrNull() ?: return null
        val arr = parsed as? JsonArray ?: return parsed
        return buildJsonArray {
            arr.forEach { el ->
                val call = el as? JsonObject ?: run {
                    add(el)
                    return@forEach
                }
                val fn = call["function"] as? JsonObject
                if (fn == null) {
                    add(call)
                    return@forEach
                }
                val fixedFn = buildJsonObject {
                    fn.forEach { (k, v) ->
                        if (k == "arguments") {
                            val str = (v as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                            put(k, normalizeToolArguments(str))
                        } else {
                            put(k, v)
                        }
                    }
                    if ("arguments" !in fn) {
                        put("arguments", "{}")
                    }
                }
                addJsonObject {
                    call.forEach { (k, v) ->
                        if (k == "function") put(k, fixedFn) else put(k, v)
                    }
                }
            }
        }
    }

    private fun dataUrl(a: com.atomind.chat.data.model.Attachment): String =
        "data:${a.resolvedMime()};base64,${a.base64()}"

    private fun mergeExtraBody(body: JsonObject, provider: ProviderConfig): String {
        val extraText = provider.extraBodyJson
        if (extraText.isBlank()) return body.toString()
        val extra = Net.obj(extraText) ?: return body.toString()
        val merged = buildJsonObject {
            body.forEach { (k, v) -> put(k, v) }
            extra.forEach { (k, v) -> put(k, v) }
        }
        return merged.toString()
    }
}

/** One streamed Responses-API function_call item while its arguments are still arriving. */
private class ResponseFunctionCall(
    var callId: String,
    var name: String,
    val arguments: StringBuilder = StringBuilder()
)
