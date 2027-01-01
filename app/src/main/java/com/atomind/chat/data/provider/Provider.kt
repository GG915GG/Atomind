package com.atomind.chat.data.provider

import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.MediaTypes
import com.atomind.chat.data.model.ModelInfo
import com.atomind.chat.data.model.ProviderConfig
import com.atomind.chat.data.model.RemoteModelMeta
import com.atomind.chat.data.model.Role
import com.atomind.chat.data.model.Usage
import kotlinx.coroutines.flow.Flow
import java.io.File

/** One turn on the wire. [reasoning] is only echoed back where a vendor supports it. */
data class ChatTurn(
    val role: Role,
    val text: String,
    val reasoning: String? = null,
    val attachments: List<Attachment> = emptyList(),
    /** Raw DeepSeek `server_tool_calls` echoed back on assistant turns. */
    val serverToolCalls: String? = null,
    /** Canonical assistant `tool_calls` JSON echoed back on the next request. */
    val toolCalls: String? = null,
    /** For [Role.TOOL] turns: the call this output answers. */
    val toolCallId: String? = null,
    /** For [Role.TOOL] turns on Gemini, which addresses results by function name. */
    val toolName: String? = null
)

/** One client-executed function the model may call. */
data class ToolSpec(
    val name: String,
    val description: String,
    /** JSON Schema object, serialized. */
    val parametersJson: String
)

data class ChatRequest(
    val provider: ProviderConfig,
    val model: ModelInfo,
    val systemPrompt: String?,
    /** Native system-role images for protocols that support content parts on system messages. */
    val systemImages: List<Attachment> = emptyList(),
    val turns: List<ChatTurn>,
    /** Canonical thinking level id, or null to leave the vendor at its default. */
    val effortId: String?,
    /** Declare DeepSeek's server-side web tools (search + read link). */
    val webSearch: Boolean = false,
    /** Native function-calling tools; empty in plain chat mode. */
    val tools: List<ToolSpec> = emptyList(),
    val temperature: Double? = null,
    val topP: Double? = null
)

sealed interface StreamEvent {
    data class Text(val delta: String) : StreamEvent
    data class Reasoning(val delta: String) : StreamEvent
    data class TokenUsage(val usage: Usage) : StreamEvent
    data class Finished(val reason: String? = null) : StreamEvent
    data class Failed(val message: String, val statusCode: Int = 0) : StreamEvent
    /** Human-readable progress from a server-side tool call (searching / opening a page). */
    data class ToolStatus(val text: String) : StreamEvent
    /** Final DeepSeek artifacts: raw `server_tool_calls` and citation array. */
    data class SearchArtifacts(val serverToolCalls: String?, val citations: String?) : StreamEvent

    /** Assistant requested tool calls; payload is the canonical `tool_calls` JSON array. */
    data class ToolCalls(val calls: String) : StreamEvent
}

/** A protocol adapter. Implementations are stateless and safe to reuse. */
interface LlmProvider {
    val protocolName: String

    /** GET the vendor model catalogue. Throws [com.atomind.chat.data.net.ApiException] on failure. */
    suspend fun listModels(provider: ProviderConfig): List<RemoteModelMeta>

    /** Streams one completion. Cancelling the collecting coroutine aborts the HTTP call. */
    fun stream(request: ChatRequest): Flow<StreamEvent>
}

/** Reads attachment bytes off disk lazily — providers only touch files they actually send. */
internal fun Attachment.bytes(): ByteArray = File(path).readBytes()

internal fun Attachment.base64(): String =
    android.util.Base64.encodeToString(bytes(), android.util.Base64.NO_WRAP)

internal fun Attachment.resolvedMime(): String =
    mimeType.ifBlank { MediaTypes.fromName(name) }

internal fun joinUrl(base: String, path: String): String {
    var b = base.trim().trimEnd('/')
    if (b.isEmpty()) b = ""
    return if (path.startsWith("/")) "$b$path" else "$b/$path"
}

/** How a vendor wants the thinking level expressed. */
enum class EffortEncoding { OPENAI_EFFORT, ANTHROPIC_BUDGET, GEMINI_BUDGET, GEMINI_LEVEL, NONE }
