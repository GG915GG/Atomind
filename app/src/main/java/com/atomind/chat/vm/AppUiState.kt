package com.atomind.chat.vm

import com.atomind.chat.data.model.AppSettings
import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.ChatMessage
import com.atomind.chat.data.model.Conversation
import com.atomind.chat.data.model.ConversationSummary
import com.atomind.chat.data.store.MemoryEntry
import com.atomind.chat.data.rp.CharacterCard
import com.atomind.chat.data.rp.WorldBook
import com.atomind.chat.data.skills.SkillEntry
import com.atomind.chat.data.model.ModelInfo
import com.atomind.chat.data.model.ProviderConfig
import androidx.compose.runtime.Immutable

sealed interface Screen {    data object Chat : Screen
    data object Onboarding : Screen
    data object Settings : Screen
    data object Providers : Screen
    data object LlmProviders : Screen
    data object TtsProviders : Screen
    data object AsrProviders : Screen
    data object SearchProviders : Screen
    data class ProviderEdit(val config: ProviderConfig, val isNew: Boolean) : Screen
    data object SystemPrompts : Screen
    data object ChatSettings : Screen
    data object Memory : Screen
    data object Skills : Screen
    /**
     * Dedicated avatar / nickname / persona page. [fromSettings] / [fromChatSettings] pick where
     * Back returns: ChatSettings > Settings > Chat.
     */
    data class Profile(
        val fromSettings: Boolean = false,
        val fromChatSettings: Boolean = false
    ) : Screen
    data object Appearance : Screen
    data object Language : Screen
    data object About : Screen
    data object Sandbox : Screen
    data object Modules : Screen
    data object Translate : Screen
    data object RpLibrary : Screen
}

/**
 * Text/reasoning that is still streaming for one assistant bubble. Kept outside [AppUiState] so a
 * token only invalidates the live bubble; the rest of the screen (drawer, composer, finished
 * messages) is not recomposed at 20–30 fps.
 */
@Immutable
data class LiveReply(
    val messageId: String = "",
    val text: String = "",
    val reasoning: String = ""
)

data class AppUiState(
    val booted: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val summaries: List<ConversationSummary> = emptyList(),
    val conversation: Conversation? = null,
    val modelsByProvider: Map<String, List<ModelInfo>> = emptyMap(),
    val loadingModelsFor: String? = null,
    val modelError: String? = null,
    val generating: Boolean = false,
    /** Id of the assistant message currently receiving streamed tokens (regenerate may target an
     *  older message, so "generating" alone cannot tell the transcript which bubble is live). */
    val streamingMessageId: String? = null,
    val pending: List<Attachment> = emptyList(),
    val screen: Screen = Screen.Chat,
    val toast: String? = null,
    val expandedReasoning: Set<String> = emptySet(),
    /** Short live status from a server-side tool (DeepSeek search / page read). */
    val searchStatus: String? = null,
    val agentStatus: String? = null,
    /** True while the platform TTS engine is reading a reply aloud. */
    val ttsSpeaking: Boolean = false,
    /** Voice-note capture in progress (DeepSeek ASR upload happens after stop). */
    val recording: Boolean = false,
    val transcribing: Boolean = false,
    /** Message whose DeepSeek speech audio is being fetched or played. */
    val ttsLoadingId: String? = null,
    /** One-shot transcript produced by DeepSeek ASR; the chat screen consumes it into its draft. */
    val voiceTranscript: String? = null,
    val ttsPlayingId: String? = null,
    /** Progress text while a Qwen custom voice is being enrolled. */
    val ttsEnrollStatus: String? = null,
    /** True while the Search settings page runs a one-shot connectivity test. */
    val searchTesting: Boolean = false,
    /** Result line of the last search test; null until a test has run. */
    val searchTestResult: String? = null,
    /** null = no test yet, true = success, false = failure. */
    val searchTestOk: Boolean? = null,
    /** Rough token usage of the next request and the window it has to fit in. */
    val contextUsed: Int = 0,
    val contextLimit: Int = 0,
    /** On-device read-only snapshot of agent long-term memory entries. */
    val memories: List<MemoryEntry> = emptyList(),
    /** Bytes currently occupied by filesDir/linux/rootfs (0 when not installed). */
    val sandboxInstalledBytes: Long = 0L,
    /** True while the sandbox rootfs is being downloaded, restored or deleted. */
    val sandboxDownloading: Boolean = false,
    /** 0..100 progress of the current sandbox download/restore. */
    val sandboxProgress: Int = 0,
    /** Last sandbox download/restore error shown on the sandbox page. */
    val sandboxError: String? = null,
    /** Whether this APK still bundles assets/linux-rootfs.tar.xz. */
    val sandboxHasAsset: Boolean = true,
    /** Loaded SillyTavern-compatible RP character cards. */
    val rpCards: List<CharacterCard> = emptyList(),
    /** Loaded SillyTavern-compatible WorldBooks / Lorebooks. */
    val rpWorldBooks: List<WorldBook> = emptyList(),
    /** RP-only conversation summaries (grouped by character card, excluded from the main drawer). */
    val rpSummaries: List<ConversationSummary> = emptyList(),
    /** Loaded SKILL.md agent skills. */
    val skills: List<SkillEntry> = emptyList(),
    /** Shows the draggable in-app floating pill to return to onboarding after skipping/browsing. */
    val onboardingReturnVisible: Boolean = false,
    /** Last visited onboarding page index so returning lands back on the same step. */
    val onboardingResumePage: Int = 0,
) {
    val conversationProvider: ProviderConfig?
        get() = conversation?.let { c -> settings.providers.firstOrNull { it.id == c.providerId } }

    val models: List<ModelInfo>
        get() = conversation?.let { modelsByProvider[it.providerId] }.orEmpty()

    val currentModel: ModelInfo?
        get() {
            val c = conversation ?: return null
            return modelsByProvider[c.providerId]?.firstOrNull { it.id == c.modelId }
        }

    val pendingMessage: ChatMessage? get() = null

    val canSend: Boolean
        get() = !generating && currentModel != null && conversationProvider != null
}
