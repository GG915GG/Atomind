package com.atomind.chat.data.model

import androidx.compose.runtime.Immutable

import kotlinx.serialization.Serializable

/**
 * Prefixes a line in [ChatMessage.reasoning] that came from a tool/search event rather than the
 * model's own thinking, so the UI can space the two apart without abusing blank lines.
 */
const val REASONING_STEP_MARK = "\u0001"

/** Wire protocol spoken by a provider endpoint. */
@Serializable
@Immutable
enum class Protocol {
    /** POST {base}/chat/completions — OpenAI, OpenRouter, DeepSeek, Moonshot, Zhipu, SiliconFlow, Ollama, vLLM… */
    OPENAI_CHAT,

    /** POST {base}/responses — OpenAI Responses API. */
    OPENAI_RESPONSES,

    /** POST {base}/messages — Anthropic Messages API. */
    ANTHROPIC,

    /** POST {base}/models/{model}:streamGenerateContent — Google Gemini. */
    GEMINI
}

/** What a model can ingest. Discovered from provider metadata + built-in knowledge, not guessed at runtime. */
@Serializable
enum class InputModality { TEXT, IMAGE, AUDIO, PDF, VIDEO, FILE }

@Serializable
enum class Role { SYSTEM, USER, ASSISTANT, TOOL }

@Serializable
@Immutable
data class Attachment(
    val id: String,
    /** image | audio | video | file */
    val kind: String,
    val name: String,
    val mimeType: String,
    /** Absolute path inside the app's private files dir. */
    val path: String,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val transcript: String? = null,
    /** Poster frame extracted for video attachments; null for every other kind. */
    val thumbnailPath: String? = null,
    /** Guest path inside the conversation's isolated Linux sandbox (e.g. /workspace/uploads/a.pdf). */
    val sandboxPath: String? = null
)

@Serializable
@Immutable
data class Usage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = 0
)

/**
 * One chat message. [text] is always what the user currently sees AND what goes back into the
 * model context — editing an assistant message therefore rewrites history, which is what makes
 * role-play steering possible. [originalText] keeps the untouched model output so the rewrite can
 * be reverted, and [excluded] drops a message from the context while leaving it on screen.
 */
@Serializable
@Immutable
data class ChatMessage(
    val id: String,
    val role: Role,
    val text: String = "",
    val attachments: List<Attachment> = emptyList(),
    val createdAt: Long = 0L,
    /** Model thinking / reasoning summary, when the provider streams one. */
    val reasoning: String? = null,
    /** Set the first time the user rewrites this message; used to offer "restore original". */
    val originalText: String? = null,
    val edited: Boolean = false,
    /** Keep it visible in the transcript but out of the context sent to the model. */
    val excluded: Boolean = false,
    val modelId: String? = null,
    val error: String? = null,
    val usage: Usage? = null,
    val stopped: Boolean = false,
    /** Raw `server_tool_calls` from DeepSeek's web tools; echoed back so earlier pages stay readable. */
    val serverToolCalls: String? = null,
    /** Raw citation array (url_citation) for the source list under the message. */
    val citations: String? = null,
    /** Step log of DeepSeek web search/fetch, shown when the user expands "搜索过程". */
    val searchTrace: String? = null,
    /** Actual search result text kept for the next turns and for context compaction. */
    val searchResults: String? = null,
    /** Regenerated replies, oldest first. [text] is variants[variantIndex] once synchronized. */
    /** Agent-only turn: kept for model context, never rendered in the transcript. */
    val internal: Boolean = false,
    /** Canonical assistant `tool_calls` JSON to echo back on the next request. */
    val toolCalls: String? = null,
    /** Set on [Role.TOOL] turns: the call being answered. */
    val toolCallId: String? = null,
    /** Tool name for [Role.TOOL] turns (needed to tell web_search from context_search). */
    val toolName: String? = null,
    /** Natural-language voice direction produced by the voice-emo tool for this reply. */
    val voiceInstruction: String? = null,
    val variants: List<String> = emptyList(),
    val variantIndex: Int = 0
)

@Serializable
@Immutable
data class Conversation(
    val id: String,
    val title: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val providerId: String = "",
    val modelId: String = "",
    /** Per-conversation free-form system prompt (role-play card). Empty = inherit the global default. */
    val systemPrompt: String = "",
    val systemPromptEnabled: Boolean = true,
    /** Images pinned into the system context; sent natively or as a fixed first user turn. */
    val systemImages: List<Attachment> = emptyList(),
    val effortId: String? = null,
    /** Web search for the next turn: the app calls DeepSeek Search and feeds results back. */
    val webSearch: Boolean = false,
    /** One-shot instruction queued when the search switch flips; sent with the next request. */
    val searchHint: String? = null,
    /** "chat" keeps it a plain conversation; "work" unlocks Agent tooling. */
    val mode: String = "chat",
    /** Legacy flag kept for old files; the app no longer exposes device-control mode. */
    val toolsEnabled: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    /** Older turns replaced by [Compaction.summary] when the window got tight. */
    val compaction: Compaction? = null,
    /** Optional SillyTavern WorldBook id bound to this conversation for dynamic lore injection. */
    val worldBookId: String? = null,
    /** Optional SillyTavern CharacterCard id; non-null keeps this chat inside the RP library instead of the main drawer. */
    val rpCardId: String? = null,
    /** Frozen SKILL.md catalog snapshot already sent in this conversation prefix (for DSH-style KV-cache-safe incremental injection). */
    val skillCatalogSnapshot: String? = null,
    /** Frozen search route/capability snapshot pinned at conversation start so switching search engines never breaks KV cache. */
    val searchRouteSnapshot: String? = null,
    /** Frozen tool-state summary pinned/compared across turns so tool changes inject a tail <system-reminder>. */
    val toolStateSnapshot: String? = null
)

/** A structured summary of the conversation prefix that no longer travels verbatim. */
@Serializable
@Immutable
data class Compaction(
    val summary: String = "",
    /** Last message id covered by [summary]; everything up to and including it is folded. */
    val throughMessageId: String = "",
    val covered: Int = 0,
    val createdAt: Long = 0L,
    val tokensBefore: Int = 0,
    /** Estimated tokens of summary + retained tail immediately after compaction. */
    val tokensAfter: Int = 0,
    /** Memory snapshot pinned at compaction time for KV-cache prefix stability across app restarts. */
    val memorySnapshot: String? = null
)

@Serializable
data class ConversationSummary(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val providerId: String,
    val modelId: String,
    val preview: String,
    val messageCount: Int,
    val mode: String = "chat",
    /** Non-null when this conversation belongs to a Role-Play character card (hidden from normal chat drawer). */
    val rpCardId: String? = null
)

@Serializable
@Immutable
data class EffortMapping(
    /** Level shown in the chat effort picker, e.g. `high`. */
    val id: String,
    /** Exact wire value sent to the API for that level, e.g. `reasoning_effort: high`. */
    val apiValue: String
)

@Serializable
@Immutable
data class ProviderModel(
    /** Value sent as `model` in the API request. */
    val id: String,
    /** Label shown in the model picker; falls back to [id] when blank. */
    val displayName: String = "",
    /** User-configured context window, overriding whatever the provider metadata says. */
    val contextWindow: Int? = null,
    /** User-configured max output tokens, overriding the provider/catalogue value. */
    val maxOutputTokens: Int? = null,
    /** Explicit input modalities; null = inherit the resolved capabilities. */
    val inputModalities: Set<InputModality>? = null,
    /** Explicit reasoning switch; null = inherit the resolved capabilities. */
    val reasoningEnabled: Boolean? = null,
    /** Effort levels exposed in chat plus their exact API wire values. */
    val effortLevels: List<EffortMapping> = emptyList()
)

@Serializable
data class ProviderConfig(
    val id: String,
    val name: String,
    val protocol: Protocol,
    val baseUrl: String,
    val apiKey: String = "",
    val extraHeaders: Map<String, String> = emptyMap(),
    /** Extra JSON merged into the request body (advanced). */
    val extraBodyJson: String = "",
    /** Overrides the model-list path when a vendor hides it somewhere unusual. */
    val modelsPath: String? = null,
    /**
     * Extra model ids typed by the user, one per line. Merged with the `/models` result (or the
     * fallback seed) so providers that do not expose a model list are still usable.
     */
    val manualModels: List<String> = emptyList(),
    /** Request-name / picker-label pairs. Takes precedence over [manualModels]. */
    val customModels: List<ProviderModel> = emptyList(),
    /** default = retry transient failures; none = fail immediately. */
    val retryStrategy: String = "default",
    /** Which built-in preset this came from, used for defaults and icons. */
    val presetId: String? = null,
    val createdAt: Long = 0L,
    val sortOrder: Int = 0
)

@Serializable
enum class ModelSource { REMOTE, KNOWN, FALLBACK }

/**
 * A model as exposed to the picker. [inputs] drives which composer buttons appear, [efforts]
 * drives the thinking-level selector — both come from provider metadata merged with the built-in
 * catalogue, so a new vendor model gets sane defaults without a code change.
 */
@Serializable
data class ModelInfo(
    val providerId: String,
    val id: String,
    val displayName: String,
    val inputs: Set<InputModality>,
    val efforts: List<String>,
    val source: ModelSource,
    val contextWindow: Int? = null,
    val description: String? = null,
    val supportsReasoningStream: Boolean = false,
    val supportsTools: Boolean = false,
    /** Maximum output tokens the model accepts, when the provider or catalogue knows it. */
    val maxOutputTokens: Int? = null,
    /** Effort id → exact API wire value, filled from the provider's custom model directory. */
    val effortApiValues: Map<String, String> = emptyMap()
) {
    val supportsImages: Boolean get() = InputModality.IMAGE in inputs
    val supportsAudio: Boolean get() = InputModality.AUDIO in inputs
    val supportsPdf: Boolean get() = InputModality.PDF in inputs
    val supportsVideo: Boolean get() = InputModality.VIDEO in inputs
    val supportsFiles: Boolean get() = InputModality.FILE in inputs
    val isReasoning: Boolean get() = efforts.isNotEmpty()

    val key: String get() = "$providerId/$id"
}

/** Canonical thinking levels; the exact wire encoding is protocol specific. */
object Efforts {
    const val NONE = "none"
    const val MINIMAL = "minimal"
    const val LOW = "low"
    const val MEDIUM = "medium"
    const val HIGH = "high"
    const val XHIGH = "xhigh"
    const val MAX = "max"

    val order = listOf(NONE, MINIMAL, LOW, MEDIUM, HIGH, XHIGH, MAX)

    val openAiEfforts = listOf(MINIMAL, LOW, MEDIUM, HIGH)
    val openAiLegacyEfforts = listOf(LOW, MEDIUM, HIGH)
    val anthropicEfforts = listOf(NONE, LOW, MEDIUM, HIGH, MAX)
    val geminiLevels = listOf(MINIMAL, LOW, MEDIUM, HIGH)
    val geminiBudgets = listOf(NONE, LOW, MEDIUM, HIGH)

    /** Levels auto-filled into a freshly added model's editable effort table. */
    val defaultCustomEfforts = listOf(LOW, HIGH, MAX, XHIGH)

    /** Identity mapping (level id == API value) for [levels], used as the editable default. */
    fun defaultMappings(levels: List<String> = defaultCustomEfforts): List<EffortMapping> =
        levels.map { EffortMapping(it, it) }

    fun rank(id: String?): Int = order.indexOf(id).let { if (it < 0) 0 else it }
    fun sort(levels: List<String>): List<String> = levels.distinct().sortedBy { rank(it) }

    /** Anthropic extended-thinking budget in tokens for a canonical level. */
    fun anthropicBudget(level: String): Int = when (level) {
        NONE -> 0
        LOW -> 2_048
        MEDIUM -> 8_192
        HIGH -> 16_384
        XHIGH, MAX -> 24_576
        else -> 8_192
    }

    /** Gemini 2.5 thinkingBudget for a canonical level (-1 = dynamic). */
    fun geminiBudget(level: String): Int = when (level) {
        NONE -> 0
        MINIMAL -> 512
        LOW -> 2_048
        MEDIUM -> 8_192
        HIGH, XHIGH, MAX -> 24_576
        else -> -1
    }
}
