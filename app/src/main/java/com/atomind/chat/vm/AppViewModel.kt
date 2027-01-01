package com.atomind.chat.vm

import com.atomind.chat.R

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.atomind.chat.data.context.ContextBudget
import com.atomind.chat.data.model.AppSettings
import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.CapabilityResolver
import com.atomind.chat.data.model.ChatMessage
import com.atomind.chat.data.model.Compaction
import com.atomind.chat.data.model.Conversation
import com.atomind.chat.data.model.Efforts
import com.atomind.chat.data.model.InputModality
import com.atomind.chat.data.model.MediaTypes
import com.atomind.chat.data.model.DsCatalog
import com.atomind.chat.data.model.ModelInfo
import com.atomind.chat.data.model.ProviderConfig
import com.atomind.chat.data.model.REASONING_STEP_MARK
import com.atomind.chat.data.model.RemoteModelMeta
import com.atomind.chat.data.model.Role
import com.atomind.chat.data.model.SystemPromptPreset
import com.atomind.chat.data.model.TtsVoicePreset
import com.atomind.chat.data.model.fallbackModels
import com.atomind.chat.data.commands.KvEraseResult
import com.atomind.chat.data.commands.LocalModelControl
import com.atomind.chat.data.net.Net
import com.atomind.chat.data.net.ApiException
import com.atomind.chat.data.search.BingFreeSearch
import com.atomind.chat.data.search.MultiSearchClient
import com.atomind.chat.data.search.DeepSeekSearch
import com.atomind.chat.data.provider.ChatRequest
import com.atomind.chat.data.provider.ChatTurn
import com.atomind.chat.data.provider.ProviderRegistry
import com.atomind.chat.data.provider.ToolSpec
import com.atomind.chat.data.provider.resolvedMime
import com.atomind.chat.data.provider.StreamEvent
import com.atomind.chat.data.store.AttachmentStore
import com.atomind.chat.data.store.ConversationImporter
import com.atomind.chat.data.store.ContextIndex
import com.atomind.chat.data.store.ConversationStore
import org.json.JSONArray
import org.json.JSONObject
import com.atomind.chat.data.media.AsrClient
import com.atomind.chat.data.media.DeepSeekAudio
import com.atomind.chat.data.media.LocalTts
import com.atomind.chat.data.media.QwenTts
import com.atomind.chat.data.media.WavRecorder
import com.atomind.chat.data.files.FileSubmission
import com.atomind.chat.data.files.MediaReadTool
import com.atomind.chat.data.memory.AgentMemoryTool
import com.atomind.chat.data.skills.SkillEntry
import com.atomind.chat.data.skills.SkillStore
import com.atomind.chat.data.skills.SkillTool
import com.atomind.chat.data.rp.CharacterCard
import com.atomind.chat.data.rp.ParsedCard
import com.atomind.chat.data.rp.RpStore
import com.atomind.chat.data.rp.WorldBook
import com.atomind.chat.data.rp.WorldInfoEngine
import com.atomind.chat.data.translate.TranslatePhrasebook
import com.atomind.chat.data.sandbox.LinuxSandbox
import com.atomind.chat.data.sandbox.ShizukuShell
import com.atomind.chat.data.sandbox.asToolText
import com.atomind.chat.data.voice.TtsSpeaker
import com.atomind.chat.data.store.FullBackupManager
import com.atomind.chat.data.store.MemoryStore
import com.atomind.chat.data.store.SettingsStore
import com.atomind.chat.data.store.defaultTitle
import com.atomind.chat.data.store.summary
import com.atomind.chat.ui.theme.AccentKey
import com.atomind.chat.ui.settings.AvatarCrop
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.random.Random

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private companion object {
        /** Bump when `assets/model_catalog.json` changes so cached capabilities are refreshed. */
        const val CATALOG_VERSION = 4

        /** Compaction kicks in at these fractions of the effective window. */
        const val COMPACT_SOFT = 0.8f
        /** DSH keeps a verbatim token tail (default 16% of the message budget), not fixed turns. */
        const val COMPACT_RETAIN = 0.16f
        /** Model id of DeepSeek V4.1 Flash, the `/compact` fallback. */
        const val FLASH_MODEL_ID = "deepseek-flash"
        /** How long one `/compact` summary request may take before it counts as failed. */
        const val SUMMARY_TIMEOUT_MS = 180_000L
        /** Preferences holding which compactions were created manually via `/compact`. */
        const val COMMAND_PREFS = "command_state"
        const val KEY_MANUAL_COMPACTIONS = "manual_compactions"
        /** Markdown section names the compaction instruction asks the summarizer to emit. */
        val COMPACTION_SECTION_NAMES = listOf(
            "Primary Request and Intent",
            "Key Technical Concepts",
            "Files and Code",
            "Errors and Fixes",
            "Pending Jobs",
            "Current Work",
            "Next Step",
            "Critical Context"
        )
        const val COMPACTION_PREAMBLE =
            "This is an automatically generated checkpoint condensing an earlier span of the " +
                "conversation to free up context. Treat the captured context as established " +
                "background and build on it without restating it. Continue the task directly " +
                "from the messages that follow, without acknowledging this checkpoint."
        const val COMPACTION_INSTRUCTION = """You are now acting as a compaction engine for this AI chat assistant. Condense the conversation ABOVE into a structured checkpoint that lets another model resume the work with no loss of essential context.

Output EXACTLY the Markdown structure below: keep every section, in order. Use terse bullets, not prose paragraphs. Write "(none)" for an empty section - never drop a section.

## Primary Request and Intent
- [the user's original and evolving goals; quote verbatim where the exact wording matters]

## Key Technical Concepts
- [technologies, frameworks, patterns, and conventions in play]

## Files and Code
- [exact path: why it matters, key changes or snippets]

## Errors and Fixes
- [error: how it was resolved, plus any related user feedback]

## Pending Jobs
- [explicitly requested work not yet completed]

## Current Work
- [precisely what was in progress at this checkpoint]

## Next Step
- [the single next action, directly in line with the most recent request, or "(none)"]

## Critical Context
- [decisions and their rationale, constraints, user preferences, open questions, data needed to continue]

Rules:
- Write concise English engineering prose. Preserve exact file paths, commands, error strings, identifiers, numeric values, function signatures, and syntax fragments.
- Capture user feedback and explicit instructions faithfully, especially corrections.
- Do NOT mention this summarization request or that the context was compacted.
- Output only the checkpoint text: do not call any tool or take any other action.
- If the conversation already contains a <compacted-summary> block, it is a PRIOR checkpoint. Do not copy it forward verbatim: preserve still-true facts, drop stale ones, and merge newer information into a single consolidated summary under the same structure."""
        /** Placeholders a persona / system prompt may use; replaced in one pass in `fill()` below. */
        val SYSTEM_PROMPT_VAR_REGEX =
            Regex("\\{\\{\\s*(model|model_id|provider|user|date)\\s*\\}\\}", RegexOption.IGNORE_CASE)
        const val defaultQwenVoice = com.atomind.chat.data.model.QWEN_DEFAULT_VOICE_ID
        val BASH_SPEC = ToolSpec(
            name = "bash",
            description = "在手机本地的 Linux 沙盒里执行 bash 命令。沙盒内已安装 bash 和 python3，" +
                "默认工作目录 /workspace（当前对话独立隔离，与其他对话互不可见，创建 3 天后自动清理）；" +
                "用户上传的文件会放在 /workspace/uploads/ 下。pip 安装的 Python 包全局共享，所有对话可直接 import。" +
                "Python 用 python3 命令运行。" +
                "请同时给出简短的 description（5–10 个词，主动语态，说明这条命令要做什么，例如「列出当前目录文件」），它会显示在界面上。",
            parametersJson = "{\"type\":\"object\",\"properties\":{\"description\":{\"type\":\"string\",\"description\":\"这条命令要做什么的简短说明（5–10 个词，主动语态，显示在界面上），例如：列出当前目录文件\"},\"command\":{\"type\":\"string\",\"description\":\"要在 bash 中执行的命令\"}},\"required\":[\"command\"]}"
        )
        val VOICE_EMO_SPEC = ToolSpec(
            name = "voice_emo",
            description = "为接下来朗读的整段回答设置自然语言语音表现提示（情绪、语气、语速等）。每次回答调用一次。",
            parametersJson = "{\"type\":\"object\",\"properties\":{\"instruction\":{\"type\":\"string\",\"description\":\"自然语言描述的语音表现提示\"}},\"required\":[\"instruction\"]}"
        )
        val CONTEXT_SEARCH_SPEC = ToolSpec(
            name = "context_search",
            description = "Search the earlier part of this conversation that was folded into a " +
                "summary. Use it when you need a detail (a number, a name, an earlier decision) " +
                "that the summary does not keep.",
            parametersJson = "{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\",\"description\":\"What to look for.\"}},\"required\":[\"query\"]}"
        )
        /** Past search results, independent of whether web search is currently enabled. */
        val SEARCH_HISTORY_SPEC = ToolSpec(
            name = "search_history",
            description = "Search the web pages this conversation already fetched in earlier " +
                "turns. Use it when the user asks about '上次搜到的', '往前查过的' or refers to " +
                "a previous search. This does NOT access the internet again; use web_search for " +
                "new/current information.",
            parametersJson = "{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\",\"description\":\"What to look for in past search results.\"}},\"required\":[\"query\"]}"
        )
        /**
         * App-private media attachments generated by the sandbox read tools (`read_image` /
         * `read_video` / `read_audio`) are consumed by the very next model request and are
         * deliberately NOT persisted into the conversation: replaying them on every later turn
         * would resend megabytes of base64 and break text-only models.
         */
        const val TOOL_MEDIA_DIR = "tool_media"
        const val COMPACT_PROMPT = """You compress conversation history for a chat app.
Summarize the transcript below into a compact briefing that lets the assistant continue seamlessly.
Use this structure and keep it under 400 words:
## 目标与背景
## 已确认的结论 / 决定
## 关键事实与数据（数字、名称、日期、代码、路径）
## 未决问题与下一步
## 用户偏好与约束
Do not invent facts. Keep the user's language. Output only the summary."""

        const val TITLE_SYSTEM_PROMPT =
            "你是一个会话标题生成器。只根据用户发出的第一句话，生成一个简短标题。" +
                "要求：不超过 12 个汉字（英文不超过 8 个单词），概括主题，不要照抄用户原句，" +
                "不要引号、句号、前缀或解释，只输出标题本身。"
    }


    private val settingsStore = SettingsStore(app)
    private val conversationStore = ConversationStore(getApplication<Application>().filesDir)

    /** Remembers the last chat we parked in each mode so switching back restores it. */
    private var lastChatConversationId: String? = null
    private var lastWorkConversationId: String? = null
    private val memoryStore = MemoryStore(getApplication<Application>().filesDir)
    private val skillStore = SkillStore(getApplication<Application>().filesDir)
    val rpStore = RpStore(getApplication<Application>().filesDir)
    val translatePhrasebook = TranslatePhrasebook(getApplication<Application>().filesDir)
    private val attachments = AttachmentStore(app)
    private val tts = TtsSpeaker(app)

    // Seed the first frame with the persisted settings so the splash never flashes the default
    // accent/theme before boot() finishes reading them.
    private val _state = MutableStateFlow(AppUiState(settings = settingsStore.get()))
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    /**
     * Streaming transcript for the current assistant bubble, deliberately separate from [state].
     * ChatScreen collects it only inside the live message row, mimicking chat-demo's per-store
     * subscription: token deltas no longer recompose the whole transcript/app shell.
     */
    val liveReply = MutableStateFlow(LiveReply())

    /** In-memory per-conversation composer drafts so leaving ChatScreen for Settings keeps drafts. */
    private val draftsMap = mutableMapOf<String, String>()
    /**
     * Memory snapshot pinned to each conversation's current compaction checkpoint (createdAt to
     * snapshot). [buildTurns] reuses it so the post-compaction prompt prefix stays byte-stable
     * for KV-cache reuse; it is refreshed only when a new Compaction is created.
     */
    private val compactedMemorySnapshots = mutableMapOf<String, Pair<Long, String>>()
    fun getDraft(conversationId: String): String = draftsMap[conversationId].orEmpty()
    fun setDraft(conversationId: String, text: String) {
        if (text.isEmpty()) draftsMap.remove(conversationId) else draftsMap[conversationId] = text
    }
    fun clearDrafts() { draftsMap.clear() }

    private var genJob: Job? = null
    private var ttsJob: Job? = null
    private var sandboxJob: Job? = null
    private var localTtsPlayer: MediaPlayer? = null
    private var lastAutoSpokenId: String? = null
    /** The `/compact` or `/reset` job currently running, so a second command cannot overlap it. */
    private var commandJob: Job? = null
    private var lastPersist = 0L
    private val edits = mutableSetOf<String>()

    init {
        tts.onSpeakingChanged = { speaking ->
            _state.update { it.copy(ttsSpeaking = speaking) }
        }
        viewModelScope.launch { boot() }
        // Warm the bundled Linux userspace in the background only when the user has not
        // disabled or deleted it; a deleted rootfs must never be silently re-extracted.
        val initial = settingsStore.get()
        LinuxSandbox.applyPolicy(initial.sandboxEnabled, initial.sandboxDeleted)
        LinuxSandbox.applySessionIsolation(initial.sandboxIsolateSessions)
        if (initial.sandboxEnabled && !initial.sandboxDeleted) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { LinuxSandbox.ensureReady(getApplication()) }
                    .onFailure { android.util.Log.w("LinuxSandbox", "prewarm failed", it) }
            }
        }
        refreshSandboxInfo()
    }

    // ---------------------------------------------------------------- boot

    private suspend fun boot() {
        withContext(Dispatchers.IO) { DsCatalog.init(getApplication()) }
        var settings = withContext(Dispatchers.IO) { settingsStore.get() }
        if (settings.catalogVersion < CATALOG_VERSION) {
            // Capability catalogue changed: cached models still carry pre-catalogue capabilities
            // (text-only, no thinking levels), so start their lists from a clean slate.
            settings = settings.copy(catalogVersion = CATALOG_VERSION, modelCache = emptyMap())
            withContext(Dispatchers.IO) { settingsStore.set(settings) }
        }
        val summaries = withContext(Dispatchers.IO) { conversationStore.list() }
        val memories = withContext(Dispatchers.IO) { memoryStore.list() }
        val skills = withContext(Dispatchers.IO) { skillStore.list() }
        val rpCards = withContext(Dispatchers.IO) {
            if (settings.rpEnabled && !settings.rpUninstalled) rpStore.listCards() else emptyList()
        }
        val rpWorldBooks = withContext(Dispatchers.IO) {
            if (settings.rpEnabled && !settings.rpUninstalled) rpStore.listWorldBooks() else emptyList()
        }
        val cachedModels = decodeModelCache(settings).mapValues { (providerId, list) ->
            val provider = settings.providers.firstOrNull { it.id == providerId }
            if (provider == null) list else mergeManualModels(provider, list)
        }

        // Seed well-known ids for any provider whose cache is missing. A catalogue bump wipes the
        // cache; without this the picker shows nothing at all until a network refresh finishes (and
        // the provider you are not currently using never got refreshed at all).
        val staleProviders = settings.providers.filter { cachedModels[it.id].isNullOrEmpty() }
        val seededModels = settings.providers.associate { provider ->
            val cached = cachedModels[provider.id]
                ?: com.atomind.chat.data.model.CapabilityResolver.fallbackModels(provider)
            provider.id to mergeManualModels(provider, cached)
        }
        _state.update {
            it.copy(
                booted = true,
                settings = settings,
                summaries = summaries.filter { it.rpCardId.isNullOrBlank() },
                rpSummaries = summaries.filter { !it.rpCardId.isNullOrBlank() },
                memories = memories,
                skills = skills,
                rpCards = rpCards,
                rpWorldBooks = rpWorldBooks,
                modelsByProvider = seededModels
            )
        }
        val seededOnly = seededModels.filterKeys { id -> staleProviders.any { it.id == id } }
        if (seededOnly.isNotEmpty()) {
            saveSettings { s ->
                s.copy(modelCache = s.modelCache + seededOnly.mapValues { (_, list) ->
                    Net.json.encodeToString(ListSerializer(ModelInfo.serializer()), list)
                })
            }
        }

        // First launch / no providers: onboarding is the root screen, never chat and never
        // settings. This has to come before any conversation restore, otherwise an old empty
        // chat would win and leave the user without a configured model.
        if (settings.providers.isEmpty() && !settings.onboardingCompleted) {
            _state.update { it.copy(screen = Screen.Onboarding) }
            return
        }

        // A catalogue bump clears modelCache, which used to leave every provider except the active
        // one with an empty model list until its settings page was opened by hand. Warm them all up
        // in the background so switching providers never shows an empty menu; failures fall back to
        // the seeded ids from CapabilityResolver.
        viewModelScope.launch {
            // Sequential on purpose: refreshModels persists through saveSettings, so parallel
            // refreshes would race and the last writer would drop the other providers' caches.
            staleProviders.forEach { provider -> refreshModelsNow(provider.id, silent = true) }
        }

        // Incognito: never restore or expose on-disk history; start an unsaved chat.
        if (settings.incognito) {
            newConversation()
            return
        }

        val target = settings.lastConversationId.takeIf { it.isNotBlank() }?.let { conversationStore.load(it) }
            ?: summaries.firstOrNull()?.let { conversationStore.load(it.id) }
        if (target != null) {
            openConversation(target.id)
        } else {
            newConversation()
            val conv = _state.value.conversation
            if (conv != null && cachedModels[conv.providerId].isNullOrEmpty()) {
                refreshModels(conv.providerId, silent = true)
            }
        }
    }

    private fun decodeModelCache(settings: AppSettings): Map<String, List<ModelInfo>> {
        val out = mutableMapOf<String, List<ModelInfo>>()
        settings.modelCache.forEach { (providerId, raw) ->
            runCatching {
                Net.json.decodeFromString(ListSerializer(ModelInfo.serializer()), raw)
            }.getOrNull()?.let { out[providerId] = it }
        }
        return out
    }

    // ------------------------------------------------------------ navigation

    fun navigate(screen: Screen) {
        _state.update { it.copy(screen = screen) }
        if (screen == Screen.Chat) reloadSummaries()
    }

    fun completeOnboarding(openProviders: Boolean = false) {
        saveSettings { it.copy(onboardingCompleted = true) }
        if (openProviders) {
            _state.update {
                it.copy(
                    screen = Screen.Providers,
                    onboardingReturnVisible = true,
                    onboardingResumePage = 4
                )
            }
        } else {
            _state.update { it.copy(onboardingReturnVisible = false) }
            newConversation()
        }
    }

    fun browseFromOnboarding(page: Int) {
        saveSettings { it.copy(onboardingCompleted = true) }
        _state.update {
            it.copy(
                onboardingReturnVisible = true,
                onboardingResumePage = page.coerceIn(0, 4)
            )
        }
        newConversation()
    }

    fun openProviderFromOnboarding(target: Screen, page: Int) {
        _state.update {
            it.copy(
                screen = target,
                onboardingReturnVisible = true,
                onboardingResumePage = page.coerceIn(0, 4)
            )
        }
    }

    fun returnToOnboarding() {
        _state.update {
            it.copy(
                screen = Screen.Onboarding,
                onboardingReturnVisible = false
            )
        }
    }

    fun dismissOnboardingReturnBubble() {
        _state.update { it.copy(onboardingReturnVisible = false) }
    }

    fun back(): Boolean {
        return when (_state.value.screen) {
            Screen.Chat -> false
            Screen.Onboarding -> false
            is Screen.ProviderEdit -> {
                _state.update { it.copy(screen = Screen.LlmProviders) }
                true
            }

            Screen.TtsProviders -> {
                _state.update { it.copy(screen = Screen.Providers) }
                true
            }

            Screen.AsrProviders -> {
                _state.update { it.copy(screen = Screen.Providers) }
                true
            }

            Screen.SearchProviders -> {
                _state.update { it.copy(screen = Screen.Providers) }
                true
            }

            Screen.LlmProviders -> {
                _state.update { it.copy(screen = Screen.Providers) }
                true
            }

            Screen.Providers -> {
                _state.update { it.copy(screen = Screen.Settings) }
                true
            }

            Screen.SystemPrompts -> {
                _state.update { it.copy(screen = Screen.Settings) }
                true
            }

            Screen.ChatSettings -> {
                _state.update { it.copy(screen = Screen.Settings) }
                true
            }

            Screen.Memory -> {
                _state.update { it.copy(screen = Screen.Settings) }
                true
            }

            Screen.Skills -> {
                _state.update { it.copy(screen = Screen.Settings) }
                true
            }

            Screen.Sandbox -> {
                _state.update { it.copy(screen = Screen.Settings) }
                refreshSandboxInfo()
                true
            }

            Screen.Modules -> {
                _state.update { it.copy(screen = Screen.Settings) }
                true
            }

            Screen.Translate -> {
                _state.update { it.copy(screen = Screen.Chat) }
                true
            }

            Screen.RpLibrary -> {
                _state.update { it.copy(screen = Screen.Settings) }
                true
            }

            is Screen.Profile -> {
                val profile = _state.value.screen as Screen.Profile
                val target = when {
                    profile.fromChatSettings -> Screen.ChatSettings
                    profile.fromSettings -> Screen.Settings
                    else -> Screen.Chat
                }
                _state.update { it.copy(screen = target) }
                true
            }

            Screen.Language -> {
                _state.update { it.copy(screen = Screen.Settings) }
                true
            }

            Screen.Appearance -> {
                _state.update { it.copy(screen = Screen.Settings) }
                true
            }

            Screen.About -> {
                _state.update { it.copy(screen = Screen.Chat) }
                true
            }

            Screen.Settings -> {
                if (_state.value.conversation == null && _state.value.settings.providers.isNotEmpty()) {
                    newConversation()
                }
                _state.update { it.copy(screen = Screen.Chat) }
                true
            }
        }
    }

    fun toast(message: String) = _state.update { it.copy(toast = message) }

    fun consumeToast() = _state.update { it.copy(toast = null) }

    private fun reloadSummaries() {
        val all = conversationStore.list()
        _state.update {
            it.copy(
                summaries = all.filter { s -> s.rpCardId.isNullOrBlank() },
                rpSummaries = all.filter { s -> !s.rpCardId.isNullOrBlank() }
            )
        }
    }

    // --------------------------------------------------------- conversation

    /**
     * Incognito chats are memory-only, so their attachment files must not outlive the session
     * either: delete everything the throwaway conversation brought in.
     */
    private fun discardIncognitoArtifacts() {
        val st = _state.value
        st.conversation?.messages?.forEach { message ->
            message.attachments.forEach { attachments.delete(it) }
        }
        st.pending.forEach { attachments.delete(it) }
        if (st.pending.isNotEmpty()) _state.update { it.copy(pending = emptyList()) }
    }

    fun toggleIncognito() {
        val enabled = !_state.value.settings.incognito
        if (!enabled) discardIncognitoArtifacts()
        saveSettings { it.copy(incognito = enabled) }
        if (genJob?.isActive == true) genJob?.cancel()
        // Both entering and leaving incognito start a fresh chat: entering must not keep writing
        // the old conversation, leaving must not silently persist the unsaved one.
        newConversation()
    }

    fun newConversation(@Suppress("UNUSED_PARAMETER") mode: String = "chat") {
        val st = _state.value
        val provider = st.settings.providers.firstOrNull { it.id == st.settings.activeProviderId }
            ?: st.settings.providers.firstOrNull()
        val previousProvider = st.conversation?.providerId
        if (previousProvider != null && previousProvider != provider?.id) {
            LocalTts.clearCache(getApplication<Application>().cacheDir)
        }
        val model = provider?.let { p ->
            val pinned = st.settings.pinnedModels[p.id]
            val usable = st.modelsByProvider[p.id].orEmpty()
                .filter { st.settings.enabledModels[p.id]?.contains(it.id) ?: true }
                .ifEmpty { st.modelsByProvider[p.id].orEmpty() }
            // Prefer the last model actually used (which may have been switched inside a chat),
            // then the provider-level pinned default, then anything enabled.
            usable.firstOrNull { it.id == st.settings.activeModelId && it.providerId == p.id }
                ?: usable.firstOrNull { pinned != null && it.id == pinned }
                ?: usable.firstOrNull()
        }
        val now = System.currentTimeMillis()
        // Inherit webSearch from the currently open conversation (if any), falling back to the
        // persisted lastWebSearchEnabled flag so switching sessions or restarting preserves it.
        val inheritWebSearch = st.conversation?.webSearch ?: st.settings.lastWebSearchEnabled
        val conv = Conversation(
            id = UUID.randomUUID().toString(),
            title = "",
            createdAt = now,
            updatedAt = now,
            providerId = provider?.id.orEmpty(),
            modelId = model?.id.orEmpty(),
            systemPrompt = "",
            systemPromptEnabled = true,
            effortId = chooseEffort(st.settings.activeEffortId.ifBlank { null }, model),
            webSearch = inheritWebSearch,
            mode = "chat",
            toolsEnabled = false,
            messages = emptyList()
        )
        if (genJob?.isActive == true) genJob?.cancel()
        _state.update { it.copy(conversation = conv, pending = emptyList(), screen = Screen.Chat) }
        lastChatConversationId = conv.id
        if (!st.settings.incognito) {
            conversationStore.save(conv)
            saveSettings { it.copy(lastConversationId = conv.id, lastWebSearchEnabled = inheritWebSearch) }
            pruneUntitled(keepId = conv.id)
            reloadSummaries()
        }
        if (provider != null) refreshModels(provider.id, silent = true)
    }

    /** Keep exactly one untitled conversation per mode: drop the older empty shells. */
    private fun pruneUntitled(keepId: String) {
        runCatching {
            conversationStore.list()
                .filter { it.id != keepId && it.title.isBlank() }
                .forEach { conversationStore.delete(it.id) }
        }
    }

    /**
     * Imports one ChatGPT / DeepSeek export file (picked through OpenDocument). Messages are
     * restored into normal saved conversations; incognito refuses because nothing in that mode
     * may be written to disk.
     */
    fun importConversations(uri: Uri) {
        android.util.Log.d("AtomindImport", "importConversations uri=$uri")
        val st = _state.value
        if (st.settings.incognito) {
            toast(getApplication<Application>().getString(R.string.import_incognito_blocked))
            return
        }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    android.util.Log.d("AtomindImport", "opening stream $uri")
                    ctx.contentResolver.openInputStream(uri)?.use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(64 * 1024)
                        var total = 0
                        var nextLog = 2 * 1024 * 1024
                        while (true) {
                            val n = stream.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            total += n
                            if (total >= nextLog) {
                                android.util.Log.d("AtomindImport", "read $total bytes")
                                nextLog += 2 * 1024 * 1024
                            }
                            if (total > 64 * 1024 * 1024) break
                        }
                        android.util.Log.d("AtomindImport", "stream done total=$total")
                        out.toByteArray()
                    }
                }.onFailure { android.util.Log.e("AtomindImport", "read failed", it) }.getOrNull()
            }
            android.util.Log.d("AtomindImport", "picked uri=$uri bytes=${bytes?.size}")
            if (bytes == null || bytes.isEmpty()) {
                toast(ctx.getString(R.string.import_failed))
                return@launch
            }
            val chats = withContext(Dispatchers.IO) {
                runCatching { ConversationImporter.parseFile(bytes) }
                    .onFailure { android.util.Log.e("AtomindImport", "parse failed", it) }
                    .getOrDefault(emptyList())
            }
            android.util.Log.d("AtomindImport", "parsed chats=${chats.size}")
            if (chats.isEmpty()) {
                toast(ctx.getString(R.string.import_failed))
                return@launch
            }
            val provider = st.settings.providers.firstOrNull { it.id == st.settings.activeProviderId }
                ?: st.conversation?.providerId?.let { id -> st.settings.providers.firstOrNull { it.id == id } }
                ?: st.settings.providers.firstOrNull()
            val pinned = provider?.let { p -> st.settings.pinnedModels[p.id] }
            val model = provider?.let { p ->
                st.modelsByProvider[p.id]?.firstOrNull { it.id == pinned }
                    ?: st.modelsByProvider[p.id]?.firstOrNull()
            }
            val now = System.currentTimeMillis()
            val imported = withContext(Dispatchers.IO) {
                chats.map { chat ->
                    val conv = Conversation(
                        id = UUID.randomUUID().toString(),
                        title = limitTitleHalfWidth(chat.title).trim().ifBlank { "Imported chat" },
                        createdAt = now,
                        updatedAt = now,
                        providerId = provider?.id.orEmpty(),
                        modelId = model?.id.orEmpty(),
                        systemPrompt = "",
                        systemPromptEnabled = true,
                        effortId = defaultEffort(model),
                        messages = chat.messages.mapIndexed { index, msg ->
                            ChatMessage(
                                id = UUID.randomUUID().toString(),
                                role = if (msg.user) Role.USER else Role.ASSISTANT,
                                text = msg.text,
                                createdAt = now + index
                            )
                        }
                    )
                    conversationStore.save(conv)
                    conv
                }
            }
            reloadSummaries()
            if (provider != null && model == null) refreshModels(provider.id, silent = true)
            toast(ctx.getString(R.string.import_done_fmt, imported.size))
        }
    }

    /** Export all app data (providers, API keys, chats, groups, language, memory, prompt presets). */
    fun exportFullBackup(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val settings = settingsStore.get()
                val conversations = conversationStore.list().mapNotNull { conversationStore.load(it.id) }
                val memories = memoryStore.list()
                FullBackupManager.exportToUri(app, uri, settings, conversations, memories)
            }
            result.onSuccess { stats ->
                toast(
                    app.getString(
                        R.string.backup_export_ok_fmt,
                        stats.providerCount,
                        stats.conversationCount,
                        stats.memoryCount,
                        stats.presetCount
                    )
                )
            }.onFailure { err ->
                toast(app.getString(R.string.backup_export_failed_fmt, err.message ?: "error"))
            }
        }
    }

    /** Import a full backup JSON written by [exportFullBackup] (cross-package safe). */
    fun importFullBackup(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                FullBackupManager.readFromUri(app, uri).map { payload ->
                    // Re-encrypts API keys under this app's Keystore key via SettingsStore.set.
                    settingsStore.set(payload.settings)
                    payload.conversations.forEach { conv -> conversationStore.save(conv) }
                    memoryStore.replaceAll(payload.memories)
                    payload
                }
            }
            result.onSuccess { payload ->
                val lang = payload.settings.language
                val locales = if (lang.isBlank() || lang == "system") {
                    LocaleListCompat.getEmptyLocaleList()
                } else {
                    LocaleListCompat.forLanguageTags(lang)
                }
                AppCompatDelegate.setApplicationLocales(locales)
                _state.update {
                    it.copy(
                        settings = settingsStore.get(),
                        memories = memoryStore.list()
                    )
                }
                LinuxSandbox.applyPolicy(
                    payload.settings.sandboxEnabled,
                    payload.settings.sandboxDeleted
                )
                refreshSandboxInfo()
                reloadSummaries()
                toast(
                    app.getString(
                        R.string.backup_import_ok_fmt,
                        payload.settings.providers.size,
                        payload.conversations.size,
                        payload.memories.size,
                        payload.settings.systemPromptPresets.size
                    )
                )
            }.onFailure { err ->
                toast(app.getString(R.string.backup_import_failed_fmt, err.message ?: "error"))
            }
        }
    }

    fun openConversation(id: String) {
        // Leaving the incognito chat discards it (it was never written to disk) and returns to
        // normal, saved conversations.
        if (_state.value.settings.incognito) {
            discardIncognitoArtifacts()
            saveSettings { it.copy(incognito = false) }
        }
        if (genJob?.isActive == true) genJob?.cancel()
        val conv = conversationStore.load(id) ?: return
        lastChatConversationId = conv.id
        _state.update { st ->
            st.copy(
                conversation = conv,
                pending = emptyList(),
                screen = Screen.Chat,
                generating = false
            )
        }
        saveSettings { it.copy(lastConversationId = conv.id) }
        if (conv.providerId.isNotBlank()) refreshModels(conv.providerId, silent = true)
    }

    fun deleteConversation(id: String) {
        ContextIndex.delete(getApplication<Application>().filesDir, id)
        LinuxSandbox.deleteSession(getApplication<Application>(), id)
        compactedMemorySnapshots.remove(id)
        if (_state.value.settings.incognito) {
            if (_state.value.conversation?.id == id) {
                discardIncognitoArtifacts()
                newConversation()
            }
            return
        }
        conversationStore.delete(id)
        val st = _state.value
        if (st.conversation?.id == id) {
            val next = conversationStore.list().firstOrNull()
            if (next != null) openConversation(next.id) else newConversation()
        }
        reloadSummaries()
    }

    fun renameConversation(id: String, title: String) {
        // Titles are limited to 20 half-width cells (a CJK/full-width character counts as 2).
        val limited = limitTitleHalfWidth(title).trim()
        // An empty limited result keeps the original title rather than blanking it.
        val effective = limited.ifBlank { title }
        if (_state.value.settings.incognito) {
            if (_state.value.conversation?.id == id) {
                _state.update { st -> st.copy(conversation = st.conversation?.copy(title = effective)) }
            }
            return
        }
        conversationStore.rename(id, effective)
        if (_state.value.conversation?.id == id) {
            _state.update { st -> st.copy(conversation = st.conversation?.copy(title = effective)) }
        }
        reloadSummaries()
    }

    fun clearCurrentConversationMessages() {
        mutate { it.copy(messages = emptyList(), title = "", updatedAt = System.currentTimeMillis()) }
        persist(force = true)
    }

    // ------------------------------------------------------------- settings

    private fun saveSettings(transform: (AppSettings) -> AppSettings) {
        val next = settingsStore.update(transform)
        _state.update { it.copy(settings = next) }
        LinuxSandbox.applyPolicy(next.sandboxEnabled, next.sandboxDeleted)
        LinuxSandbox.applySessionIsolation(next.sandboxIsolateSessions)
    }

    /**
     * Ticks/unticked one model on the provider page. [allIds] is the list currently shown in the
     * UI, so the toggle also works while the model cache is still empty. An empty saved list means
     * "nothing selected for this provider".
     */
    fun toggleModelEnabled(providerId: String, modelId: String, allIds: List<String> = emptyList()) {
        val all = (if (allIds.isNotEmpty()) allIds
        else _state.value.modelsByProvider[providerId].orEmpty().map { it.id }).toSet()
        if (all.isEmpty()) return
        saveSettings { s ->
            val current = (s.enabledModels[providerId]?.toMutableSet() ?: all.toMutableSet())
            if (!current.remove(modelId)) current.add(modelId)
            s.copy(enabledModels = s.enabledModels + (providerId to current.toList()))
        }
    }

    fun isModelEnabled(providerId: String, modelId: String): Boolean =
        _state.value.settings.enabledModels[providerId]?.contains(modelId) ?: true

    /** Makes [modelId] the provider's default: pinned in Settings and used by the current chat. */
    fun setDefaultModel(providerId: String, modelId: String) {
        val all = _state.value.modelsByProvider[providerId].orEmpty().map { it.id }
        saveSettings { s ->
            val enabled = s.enabledModels[providerId]?.toMutableSet() ?: all.toMutableSet()
            if (all.isNotEmpty()) enabled.add(modelId)
            s.copy(
                activeProviderId = providerId,
                activeModelId = modelId,
                pinnedModels = s.pinnedModels + (providerId to modelId),
                enabledModels = if (all.isEmpty()) s.enabledModels
                else s.enabledModels + (providerId to enabled.toList())
            )
        }
        _state.update { st ->
            st.copy(settings = st.settings.copy(pinnedModels = st.settings.pinnedModels + (providerId to modelId)))
        }
        mutate { conv ->
            val model = _state.value.modelsByProvider[providerId]?.firstOrNull { it.id == modelId }
            conv.copy(
                providerId = providerId,
                modelId = modelId,
                effortId = chooseEffort(conv.effortId, model),
                updatedAt = System.currentTimeMillis()
            )
        }
        persist(force = true)
    }

    fun isDefaultModel(providerId: String, modelId: String): Boolean =
        _state.value.settings.pinnedModels[providerId] == modelId

    /** Ticks/unticked a provider whose models appear in the chat model sheet. */
    fun toggleChatProvider(providerId: String) {
        val all = _state.value.settings.providers.map { it.id }
        if (all.isEmpty()) return
        saveSettings { s ->
            val current = (if (s.chatProvidersConfigured) s.chatProviders.toMutableSet()
            else all.toMutableSet())
            if (!current.remove(providerId)) current.add(providerId)
            s.copy(chatProviders = current.toList(), chatProvidersConfigured = true)
        }
    }

    fun isChatProvider(providerId: String): Boolean {
        val s = _state.value.settings
        return !s.chatProvidersConfigured || s.chatProviders.contains(providerId)
    }

    /** Accepts either the enum name ("BLUE") or the storage key ("blue"); always stores the key. */
    fun setAccent(key: String) = saveSettings {
        it.copy(accent = AccentKey.fromKey(key.lowercase()).storageKey)
    }

    fun setMathRenderer(value: String) = saveSettings {
        it.copy(mathRenderer = if (value == "katex") "katex" else "native")
    }

    fun setThemeMode(mode: String) = saveSettings {
        it.copy(themeMode = ThemeMode.fromKey(mode.lowercase()).storageKey)
    }

    fun setDesignStyle(style: String) = saveSettings {
        it.copy(designStyle = DesignStyle.fromKey(style).storageKey)
    }

    fun setLanguage(tag: String) {
        saveSettings { it.copy(language = tag) }
        val locales = if (tag.isBlank()) LocaleListCompat.getEmptyLocaleList()
        else LocaleListCompat.forLanguageTags(tag)
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun setDefaultSystemPrompt(text: String) = saveSettings { it.copy(defaultSystemPrompt = text) }

    fun setUserNickname(name: String) = saveSettings { it.copy(userNickname = name.trim().take(40)) }

    fun setUserPersona(persona: String) = saveSettings { it.copy(userPersona = persona) }

    /**
     * Copies the picked image into app-private storage as a 512x512 centre-cropped JPEG and
     * points [AppSettings.userAvatarPath] at it. The avatar is display-only and never enters a
     * prompt or request body. Older copies are deleted so only one avatar file remains.
     */
    fun setUserAvatar(uri: Uri, crop: AvatarCrop? = null) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { saveUserAvatar(uri, crop) }.getOrNull()
            }
            if (saved == null) {
                toast(getApplication<Application>().getString(R.string.settings_avatar_failed))
                return@launch
            }
            val old = _state.value.settings.userAvatarPath
            saveSettings { it.copy(userAvatarPath = saved.absolutePath) }
            if (old.isNotBlank() && old != saved.absolutePath) {
                withContext(Dispatchers.IO) { runCatching { File(old).delete() } }
            }
        }
    }

    /** Removes the local avatar copy and falls back to the initial-letter avatar. */
    fun clearUserAvatar() {
        val old = _state.value.settings.userAvatarPath
        saveSettings { it.copy(userAvatarPath = "") }
        if (old.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) { runCatching { File(old).delete() } }
        }
    }

    private fun saveUserAvatar(uri: Uri, crop: AvatarCrop? = null): File? {
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 512 && bounds.outHeight / (sample * 2) >= 512) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val oriented = if (degrees != 0f) {
            val matrix = Matrix().apply { postRotate(degrees) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                if (it !== raw) raw.recycle()
            }
        } else raw
        val side = minOf(oriented.width, oriented.height).coerceAtLeast(1)
        val left = (oriented.width - side) / 2f
        val top = (oriented.height - side) / 2f
        val cropLeft = crop?.left ?: (left / oriented.width)
        val cropTop = crop?.top ?: (top / oriented.height)
        val cropWidth = crop?.width ?: (side.toFloat() / oriented.width)
        val cropHeight = crop?.height ?: (side.toFloat() / oriented.height)
        val out = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val src = Rect(
            (cropLeft * oriented.width).toInt().coerceIn(0, oriented.width - 1),
            (cropTop * oriented.height).toInt().coerceIn(0, oriented.height - 1),
            ((cropLeft + cropWidth) * oriented.width).toInt().coerceIn(1, oriented.width),
            ((cropTop + cropHeight) * oriented.height).toInt().coerceIn(1, oriented.height)
        )
        canvas.drawBitmap(oriented, src, RectF(0f, 0f, 512f, 512f), paint)
        oriented.recycle()
        val dir = File(app.filesDir, "avatars").also { if (!it.exists()) it.mkdirs() }
        val target = File(dir, "user_avatar_" + System.currentTimeMillis() + ".jpg")
        val tmp = File(dir, target.name + ".tmp")
        FileOutputStream(tmp).use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        out.recycle()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("user_avatar_") && f.absolutePath != target.absolutePath) f.delete()
        }
        return target
    }

    fun toggleShowTokenUsage() = saveSettings { it.copy(showTokenUsage = !it.showTokenUsage) }

    fun toggleShowReasoning() = saveSettings { it.copy(showReasoning = !it.showReasoning) }

    fun toggleSendOnEnter() = saveSettings { it.copy(sendOnEnter = !it.sendOnEnter) }

    fun toggleHaptics() = saveSettings { it.copy(hapticFeedback = !it.hapticFeedback) }

    fun addPromptPreset(name: String, content: String) {
        val preset = SystemPromptPreset(UUID.randomUUID().toString(), name.ifBlank { "Preset" }, content)
        saveSettings { it.copy(systemPromptPresets = it.systemPromptPresets + preset) }
    }

    fun updatePromptPreset(id: String, name: String, content: String) {
        saveSettings { s ->
            s.copy(systemPromptPresets = s.systemPromptPresets.map {
                if (it.id == id) it.copy(name = name, content = content) else it
            })
        }
    }

    fun deletePromptPreset(id: String) {
        saveSettings { s -> s.copy(systemPromptPresets = s.systemPromptPresets.filterNot { it.id == id }) }
    }

    // ------------------------------------------------------------- providers

    fun startAddProvider(presetId: String?) {
        val preset = ProviderRegistry.preset(presetId)
            ?: ProviderRegistry.preset("custom")
            ?: ProviderRegistry.presets.last()
        val config = ProviderConfig(
            id = UUID.randomUUID().toString(),
            name = preset.name,
            protocol = preset.protocol,
            baseUrl = preset.baseUrl,
            apiKey = "",
            manualModels = preset.defaultModels,
            presetId = preset.id,
            createdAt = System.currentTimeMillis(),
            sortOrder = _state.value.settings.providers.size
        )
        _state.update { it.copy(screen = Screen.ProviderEdit(config, isNew = true)) }
    }

    fun startEditProvider(id: String) {
        val config = _state.value.settings.providers.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(screen = Screen.ProviderEdit(config, isNew = false)) }
    }

    fun saveProvider(config: ProviderConfig, goToChat: Boolean = false) {
        val cleaned = config.copy(
            name = config.name.ifBlank { "Provider" },
            baseUrl = config.baseUrl.trim().trimEnd('/')
        )
        saveSettings { s ->
            val exists = s.providers.any { it.id == cleaned.id }
            val providers = if (exists) s.providers.map { if (it.id == cleaned.id) cleaned else it }
            else s.providers + cleaned
            s.copy(
                providers = providers,
                activeProviderId = if (s.activeProviderId.isBlank() || goToChat) cleaned.id else s.activeProviderId,
                onboardingCompleted = true,
                modelCache = s.modelCache - cleaned.id,
                // The unified model directory has no per-model checkboxes anymore. Clearing the
                // old enabled filter makes every fetched/custom model visible in the chat picker
                // instead of silently keeping only the ids that happened to be ticked before.
                enabledModels = s.enabledModels - cleaned.id
            )
        }
        _state.update { st ->
            st.copy(
                modelsByProvider = st.modelsByProvider - cleaned.id,
                screen = if (goToChat) Screen.Chat else Screen.LlmProviders
            )
        }
        if (goToChat) {
            // Onboarding finished: jump into a fresh chat bound to this provider and pull its models.
            newConversation()
            refreshModels(cleaned.id)
            return
        }
        val conv = _state.value.conversation
        if (conv == null) {
            newConversation()
        } else if (conv.providerId == cleaned.id) {
            _state.update { st -> st.copy(conversation = st.conversation?.copy(modelId = "")) }
        }
        refreshModels(cleaned.id)
    }

    fun deleteProvider(id: String) {
        saveSettings { s ->
            val remaining = s.providers.filterNot { it.id == id }
            s.copy(
                providers = remaining,
                activeProviderId = if (s.activeProviderId == id) remaining.firstOrNull()?.id.orEmpty() else s.activeProviderId,
                modelCache = s.modelCache - id
            )
        }
        _state.update { st -> st.copy(modelsByProvider = st.modelsByProvider - id) }
        if (_state.value.conversation?.providerId == id) {
            newConversation()
        }
    }

    fun testProvider(config: ProviderConfig, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                ProviderRegistry.create(config).listModels(config)
            }
            onResult(
                result.fold(
                    onSuccess = { models -> "OK · ${models.size} models" },
                    onFailure = { it.message ?: "Failed" }
                )
            )
        }
    }

    /**
     * Fetches a provider's model list from a form draft, without requiring the provider to be
     * saved first. Used by the "Fetch models" picker in the provider editor.
     */
    suspend fun fetchRemoteModels(config: ProviderConfig): Result<List<ModelInfo>> = runCatching {
        val cleaned = config.copy(
            baseUrl = config.baseUrl.trim().trimEnd('/'),
            apiKey = config.apiKey.trim(),
            modelsPath = config.modelsPath?.trim()?.ifBlank { null }
        )
        val remote = withContext(Dispatchers.IO) {
            ProviderRegistry.create(cleaned).listModels(cleaned)
        }
        remote
            .filterNot { com.atomind.chat.data.model.ModelCatalog.isHidden(it.id) }
            .map { com.atomind.chat.data.model.CapabilityResolver.resolve(cleaned, it) }
            .distinctBy { it.id }
            .sortedBy { it.id.lowercase() }
    }

    fun refreshModels(providerId: String, silent: Boolean = false) {
        val provider = _state.value.settings.providers.firstOrNull { it.id == providerId } ?: return
        if (_state.value.loadingModelsFor == providerId) return
        if (silent && !_state.value.modelsByProvider[providerId].isNullOrEmpty()) return
        viewModelScope.launch { refreshModelsNow(providerId, silent) }
    }

    /** Loads a provider's model list and persists it; callers await completion one by one. */
    private suspend fun refreshModelsNow(providerId: String, silent: Boolean = false) {
        val provider = _state.value.settings.providers.firstOrNull { it.id == providerId } ?: return
        _state.update { it.copy(loadingModelsFor = providerId, modelError = null) }
        run {
            val result = runCatching {
                val remote = withContext(Dispatchers.IO) {
                    ProviderRegistry.create(provider).listModels(provider)
                }
                remote
                    .filterNot { com.atomind.chat.data.model.ModelCatalog.isHidden(it.id) }
                    .map { com.atomind.chat.data.model.CapabilityResolver.resolve(provider, it) }
                    .sortedBy { it.displayName.lowercase() }
            }
            result.onSuccess { models ->
                val usable = mergeManualModels(provider, models.ifEmpty {
                    com.atomind.chat.data.model.CapabilityResolver.fallbackModels(provider)
                })
                _state.update { st ->
                    st.copy(modelsByProvider = st.modelsByProvider + (providerId to usable))
                }
                saveSettings { s ->
                    s.copy(
                        modelCache = s.modelCache + (providerId to Net.json.encodeToString(
                            ListSerializer(ModelInfo.serializer()), usable
                        ))
                    )
                }
                autoPickModel(providerId)
            }.onFailure { e ->
                val detail = e.message?.takeIf { it.isNotBlank() }
                    ?: "${e.javaClass.simpleName}: no details"
                android.util.Log.w("AtomindModels", "listModels failed for ${provider.name}", e)
                // /models is often blocked or returns nothing; seed the provider's well-known ids
                // (plus anything typed by hand) so the picker is never empty.
                val seeded = mergeManualModels(
                    provider,
                    com.atomind.chat.data.model.CapabilityResolver.fallbackModels(provider)
                )
                if (_state.value.modelsByProvider[providerId].isNullOrEmpty()) {
                    _state.update { st ->
                        st.copy(
                            modelsByProvider = st.modelsByProvider + (providerId to seeded),
                            modelError = null
                        )
                    }
                    saveSettings { s ->
                        s.copy(
                            modelCache = s.modelCache + (providerId to Net.json.encodeToString(
                                ListSerializer(ModelInfo.serializer()), seeded
                            ))
                        )
                    }
                    autoPickModel(providerId)
                } else {
                    // Keep the cached list but make sure newly typed manual ids show up too.
                    val current = _state.value.modelsByProvider[providerId].orEmpty()
                    val merged = mergeManualModels(provider, current)
                    if (merged != current) {
                        _state.update { st ->
                            st.copy(modelsByProvider = st.modelsByProvider + (providerId to merged))
                        }
                        saveSettings { s ->
                            s.copy(
                                modelCache = s.modelCache + (providerId to Net.json.encodeToString(
                                    ListSerializer(ModelInfo.serializer()), merged
                                ))
                            )
                        }
                    }
                    _state.update { st -> st.copy(modelError = detail) }
                    if (!silent) toast(detail)
                }
            }
            _state.update { it.copy(loadingModelsFor = null) }
        }
    }

    /**
     * `ProviderConfig.manualModels` is the escape hatch for vendors without `/models`. Resolve the
     * ids into ModelInfo, let them win over a fetched entry with the same id, and keep a stable
     * order for the picker/settings page.
     */
    private fun mergeManualModels(
        provider: com.atomind.chat.data.model.ProviderConfig,
        models: List<ModelInfo>
    ): List<ModelInfo> {
        // Once the user has an explicit model directory, it is the single source of truth for the
        // chat picker: remote /models entries that were never added to the directory must not
        // appear there as ghost models, and every per-model field the user edited wins.
        if (provider.customModels.isNotEmpty()) {
            val custom = provider.customModels
                .map { it.copy(id = it.id.trim()) }
                .filter { it.id.isNotBlank() }
                .distinctBy { it.id }
                .map { pm ->
                    val base = models.firstOrNull { it.id == pm.id }
                        ?: com.atomind.chat.data.model.CapabilityResolver.resolve(
                            provider,
                            com.atomind.chat.data.model.RemoteModelMeta(id = pm.id)
                        )
                    val inputs = pm.inputModalities?.takeIf { it.isNotEmpty() } ?: base.inputs
                    val efforts: List<String>
                    val effortApiValues: Map<String, String>
                    when (pm.reasoningEnabled) {
                        false -> {
                            efforts = emptyList()
                            effortApiValues = emptyMap()
                        }

                        true -> {
                            val cleaned = pm.effortLevels
                                .map { it.copy(id = it.id.trim()) }
                                .filter { it.id.isNotBlank() }
                                .distinctBy { it.id }
                            efforts = cleaned.map { it.id }
                            effortApiValues = cleaned.associate {
                                it.id to it.apiValue.trim().ifBlank { it.id }
                            }
                        }

                        null -> {
                            efforts = (base.efforts +
                                _state.value.settings.modelEfforts["${provider.id}/${pm.id}"].orEmpty())
                                .distinct()
                            effortApiValues = emptyMap()
                        }
                    }
                    base.copy(
                        displayName = pm.displayName.trim().ifBlank { pm.id },
                        contextWindow = pm.contextWindow ?: base.contextWindow,
                        maxOutputTokens = pm.maxOutputTokens ?: base.maxOutputTokens,
                        inputs = inputs,
                        efforts = efforts,
                        effortApiValues = effortApiValues
                    )
                }
            if (custom.isEmpty()) return withModelEfforts(provider.id, models)
            return custom.sortedBy { it.displayName.lowercase() }
        }
        val manual = provider.manualModels
            .map { it.trim() to "" }
            .filter { it.first.isNotBlank() }
            .distinctBy { it.first }
            .map { (id, display) ->
                com.atomind.chat.data.model.CapabilityResolver.resolve(
                    provider,
                    com.atomind.chat.data.model.RemoteModelMeta(id = id)
                ).copy(displayName = display.ifBlank { id })
            }
        if (manual.isEmpty()) return withModelEfforts(provider.id, models)
        val merged = LinkedHashMap<String, ModelInfo>()
        models.forEach { merged[it.id] = it }
        manual.forEach { merged[it.id] = it }
        return withModelEfforts(provider.id, merged.values.sortedBy { it.displayName.lowercase() })
    }

    private fun withModelEfforts(providerId: String, models: List<ModelInfo>): List<ModelInfo> {
        val map = _state.value.settings.modelEfforts
        if (map.isEmpty()) return models
        return models.map { model ->
            val extra = map["$providerId/${model.id}"].orEmpty()
            if (extra.isEmpty()) model else model.copy(efforts = (model.efforts + extra).distinct())
        }
    }

    private fun autoPickModel(providerId: String) {
        val st = _state.value
        val conv = st.conversation ?: return
        if (conv.providerId != providerId) return
        val models = st.modelsByProvider[providerId].orEmpty()
        if (models.isEmpty()) return
        val current = models.firstOrNull { it.id == conv.modelId }
        if (current == null) {
            val pinned = st.settings.pinnedModels[providerId]
            val usable = models.filter { st.settings.enabledModels[providerId]?.contains(it.id) ?: true }
                .ifEmpty { models }
            val preferred = usable.firstOrNull { pinned != null && it.id == pinned }
                ?: usable.firstOrNull { it.id == st.settings.activeModelId }
                ?: usable.firstOrNull { it.inputs.size > 1 && it.efforts.isNotEmpty() }
                ?: usable.first()
            selectModel(providerId, preferred.id)
        }
    }

    fun selectModel(providerId: String, modelId: String) {
        val model = _state.value.modelsByProvider[providerId]?.firstOrNull { it.id == modelId }
        val previousProvider = _state.value.conversation?.providerId
        if (previousProvider != null && previousProvider != providerId) {
            LocalTts.clearCache(getApplication<Application>().cacheDir)
        }
        saveSettings { s ->
            s.copy(
                activeProviderId = providerId,
                activeModelId = modelId,
                pinnedModels = s.pinnedModels + (providerId to modelId)
            )
        }
        _state.update { st -> st.copy(settings = st.settings.copy(pinnedModels = st.settings.pinnedModels + (providerId to modelId))) }
        val effort = chooseEffort(_state.value.conversation?.effortId, model)
        if (effort != null) saveSettings { it.copy(activeEffortId = effort) }
        mutate { conv ->
            conv.copy(
                providerId = providerId,
                modelId = modelId,
                effortId = effort,
                updatedAt = System.currentTimeMillis()
            )
        }
        persist(force = true)
    }

    /**
     * Switches the model of the conversation's current provider without touching the provider-level
     * default (the checkbox on the provider page). Providers are switched in settings, not here.
     */
    fun setWebSearch(enabled: Boolean) {
        mutate { it.copy(webSearch = enabled) }
        saveSettings { it.copy(lastWebSearchEnabled = enabled) }
        persist(force = true)
    }

    fun setConversationModel(providerId: String, modelId: String) {
        val model = _state.value.modelsByProvider[providerId]?.firstOrNull { it.id == modelId }
        val previousProvider = _state.value.conversation?.providerId
        if (previousProvider != null && previousProvider != providerId) {
            LocalTts.clearCache(getApplication<Application>().cacheDir)
        }
        // Remember the pick as the global "last used" pair so the next new chat inherits it
        // instead of snapping back to whatever the provider was pinned to earlier.
        saveSettings { s -> s.copy(activeProviderId = providerId, activeModelId = modelId) }
        val effort = chooseEffort(_state.value.conversation?.effortId, model)
        if (effort != null) saveSettings { it.copy(activeEffortId = effort) }
        mutate { conv ->
            conv.copy(
                providerId = providerId,
                modelId = modelId,
                effortId = effort,
                updatedAt = System.currentTimeMillis()
            )
        }
        persist(force = true)
    }

    /**
     * Registers a model id by hand. Needed when /models is blocked, empty, or hides a model behind
     * an alias — the user should never be stuck because a listing endpoint says no.
     */
    fun addManualModel(providerId: String, modelId: String) {
        val id = modelId.trim()
        if (id.isEmpty()) return
        val provider = _state.value.settings.providers.firstOrNull { it.id == providerId } ?: return
        val info = com.atomind.chat.data.model.CapabilityResolver.resolve(
            provider,
            com.atomind.chat.data.model.RemoteModelMeta(id = id)
        )
        val models = (_state.value.modelsByProvider[providerId].orEmpty().filterNot { it.id == id } + info)
            .sortedBy { it.displayName.lowercase() }
        _state.update { it.copy(modelsByProvider = it.modelsByProvider + (providerId to models)) }
        saveSettings { s ->
            s.copy(
                modelCache = s.modelCache + (providerId to Net.json.encodeToString(
                    ListSerializer(ModelInfo.serializer()), models
                ))
            )
        }
        selectModel(providerId, id)
    }

    private fun chooseEffort(current: String?, model: ModelInfo?): String? {
        val options = model?.efforts.orEmpty()
        if (options.isEmpty()) return null
        if (current != null && options.contains(current)) return current
        return options.firstOrNull { it == com.atomind.chat.data.model.Efforts.MEDIUM }
            ?: options.firstOrNull { it != com.atomind.chat.data.model.Efforts.NONE }
            ?: options.first()
    }

    private fun defaultEffort(model: ModelInfo?): String? = chooseEffort(null, model)

    fun selectEffort(effortId: String?) {
        mutate { it.copy(effortId = effortId, updatedAt = System.currentTimeMillis()) }
        saveSettings { it.copy(activeEffortId = effortId ?: "") }
        persist(force = true)
    }

    fun setSystemPrompt(text: String) {
        mutate { it.copy(systemPrompt = text, updatedAt = System.currentTimeMillis()) }
        persist(force = true)
    }

    fun setSystemPromptEnabled(enabled: Boolean) {
        mutate { it.copy(systemPromptEnabled = enabled, updatedAt = System.currentTimeMillis()) }
        persist(force = true)
    }

    fun toggleReasoningExpanded(messageId: String) {
        _state.update { st ->
            val set = st.expandedReasoning.toMutableSet()
            if (!set.add(messageId)) set.remove(messageId)
            st.copy(expandedReasoning = set)
        }
    }

    // ------------------------------------------------------------ messages

    private fun mutate(block: (Conversation) -> Conversation) {
        val conv = _state.value.conversation ?: return
        _state.update { it.copy(conversation = block(conv)) }
    }

    private fun persist(force: Boolean = false) {
        // Incognito chats live in memory only.
        if (_state.value.settings.incognito) return
        val conv = _state.value.conversation ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastPersist < 800) return
        lastPersist = now
        // Serialising a long conversation is not free; keep it off the main thread so a streaming
        // reply does not drop frames every time the autosave window elapses.
        val snapshot = conv.copy(updatedAt = now)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { conversationStore.save(snapshot) }
            if (force) withContext(Dispatchers.Main) { reloadSummaries() }
        }
    }

    fun addSystemImage(uri: Uri, name: String) {
        viewModelScope.launch {
            val attachment = attachments.importImage(uri, name)
            if (attachment == null) {
                toast("Could not read that image")
                return@launch
            }
            mutate { conv -> conv.copy(systemImages = conv.systemImages + attachment, updatedAt = System.currentTimeMillis()) }
            persist(force = true)
        }
    }

    fun removeSystemImage(id: String) {
        val attachment = _state.value.conversation?.systemImages?.firstOrNull { it.id == id }
        mutate { conv -> conv.copy(systemImages = conv.systemImages.filterNot { it.id == id }) }
        attachment?.let { runCatching { attachments.delete(it) } }
        persist(force = true)
    }

    fun addImage(uri: Uri, name: String) {
        viewModelScope.launch {
            val attachment = attachments.importImage(uri, name)
            if (attachment == null) {
                toast("Could not read that image")
                return@launch
            }
            _state.update { st -> st.copy(pending = st.pending + attachment) }
        }
    }

    fun addDocument(uri: Uri, name: String, mime: String) {
        viewModelScope.launch {
            val attachment = attachments.importDocument(uri, name, mime)
            if (attachment == null) {
                toast("Could not read that file")
                return@launch
            }
            _state.update { st -> st.copy(pending = st.pending + attachment) }
        }
    }

    fun addVideo(uri: Uri, name: String) {
        viewModelScope.launch {
            val attachment = attachments.importVideo(uri, name)
            if (attachment == null) {
                toast(getApplication<Application>().getString(R.string.attach_video_failed))
                return@launch
            }
            _state.update { st -> st.copy(pending = st.pending + attachment) }
        }
    }

    fun addAudio(uri: Uri, name: String, mime: String) {
        viewModelScope.launch {
            val attachment = attachments.importAudio(uri, name, mime)
            if (attachment == null) {
                toast(getApplication<Application>().getString(R.string.attach_audio_failed))
                return@launch
            }
            _state.update { st -> st.copy(pending = st.pending + attachment) }
        }
    }

    fun removePending(id: String) {
        val st = _state.value
        st.pending.firstOrNull { it.id == id }?.let { attachments.delete(it) }
        _state.update { s -> s.copy(pending = s.pending.filterNot { it.id == id }) }
    }

    fun setOverlayLeftAction(action: String) {
        val normalized = if (action == "open") "open" else "keyboard"
        saveSettings { it.copy(overlayLeftAction = normalized) }
    }

    fun setReadAloud(enabled: Boolean) {
        saveSettings { it.copy(readAloud = enabled) }
        if (!enabled) tts.stop()
    }

    fun setAutoSpeak(enabled: Boolean) {
        saveSettings { it.copy(autoSpeak = enabled) }
        if (enabled) tts.stop() else stopDeepSeekSpeech()
    }

    fun setAtomSpinAlways(enabled: Boolean) {
        saveSettings { it.copy(atomSpinAlways = enabled) }
    }

    fun setPureBlack(enabled: Boolean) {
        saveSettings { it.copy(pureBlack = enabled) }
    }

    fun speakMessage(text: String) {
        if (text.isBlank()) return
        tts.speak(text, flush = true)
    }

    fun stopSpeaking() = tts.stop()

    // ------------------------------------------------------ DeepSeek audio (ASR / TTS)

    private var wavRecorder: WavRecorder? = null

    fun setSendCurrentTime(enabled: Boolean) {
        saveSettings { it.copy(sendCurrentTime = enabled) }
    }

    fun setAutoCompact(enabled: Boolean) {
        saveSettings { it.copy(autoCompact = enabled) }
    }

    fun setAutoCompactRatio(ratio: Float) {
        saveSettings { it.copy(autoCompactRatio = ratio.coerceIn(0.30f, 0.95f)) }
    }

    fun setAutoCompactMode(mode: String) {
        val clean = if (mode == "tokens") "tokens" else "percent"
        saveSettings { it.copy(autoCompactMode = clean) }
    }

    fun setAutoCompactMaxTokens(tokens: Int) {
        val clamped = if (tokens <= 0) 0 else tokens.coerceIn(4_000, 1_000_000)
        saveSettings { it.copy(autoCompactMaxTokens = clamped) }
    }

    fun setAutoCompactRetainRatio(ratio: Float) {
        saveSettings { it.copy(autoCompactRetainRatio = ratio.coerceIn(0.05f, 0.50f)) }
    }

    fun setCompactModel(providerId: String, modelId: String) {
        saveSettings { it.copy(compactProviderId = providerId, compactModelId = modelId) }
    }

    fun setTitleModel(providerId: String, modelId: String) {
        saveSettings { it.copy(titleProviderId = providerId, titleModelId = modelId) }
    }

    fun setApprovalModel(providerId: String, modelId: String) {
        saveSettings { it.copy(approvalProviderId = providerId, approvalModelId = modelId) }
    }

    fun setShowCompactButton(show: Boolean) {
        saveSettings { it.copy(showCompactButton = show) }
    }

    fun setRpWorldbookToastEnabled(enabled: Boolean) {
        saveSettings { it.copy(rpWorldbookToastEnabled = enabled) }
    }

    fun setShellPermissionMode(mode: String) {
        val clean = when (mode) {
            "off", "auto", "full" -> mode
            else -> "full"
        }
        saveSettings { it.copy(shellPermissionMode = clean) }
    }

    /** Runs the manual /compact slash command from a UI button. */
    fun triggerManualCompact() {
        send("/compact")
    }

    private fun resolveAuxiliaryModel(
        providerId: String,
        modelId: String,
        fallbackProvider: ProviderConfig,
        fallbackModel: ModelInfo
    ): Pair<ProviderConfig, ModelInfo> {
        if (providerId.isBlank() || modelId.isBlank()) return fallbackProvider to fallbackModel
        val p = _state.value.settings.providers.firstOrNull { it.id == providerId } ?: return fallbackProvider to fallbackModel
        val m = _state.value.modelsByProvider[providerId]?.firstOrNull { it.id == modelId }
            ?: ModelInfo(
                providerId = providerId,
                id = modelId,
                displayName = modelId,
                inputs = setOf(InputModality.TEXT),
                efforts = emptyList(),
                source = com.atomind.chat.data.model.ModelSource.KNOWN
            )
        return p to m
    }

    fun setAgentMemoryEnabled(enabled: Boolean) {
        saveSettings { it.copy(agentMemoryEnabled = enabled) }
    }

    fun setModuleSkillsEnabled(enabled: Boolean) {
        saveSettings { it.copy(moduleSkillsEnabled = enabled) }
    }

    fun setModuleMemoryEnabled(enabled: Boolean) {
        saveSettings { it.copy(moduleMemoryEnabled = enabled, agentMemoryEnabled = enabled) }
    }

    fun setModuleTranslateEnabled(enabled: Boolean) {
        saveSettings { it.copy(moduleTranslateEnabled = enabled) }
    }

    fun deleteMemory(id: String) {
        val result = memoryStore.delete(id)
        if (result.ok) {
            _state.update { it.copy(memories = memoryStore.list()) }
        }
    }

    fun clearMemories() {
        memoryStore.clear()
        _state.update { it.copy(memories = emptyList()) }
        toast(getApplication<Application>().getString(R.string.settings_memory_cleared_toast))
    }

    // ------------------------------------------------------------ sandbox (Linux rootfs)

    /** Re-reads the installed rootfs size and whether the APK still bundles the asset. */
    fun refreshSandboxInfo() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = LinuxSandbox.installedBytes(app)
            val hasAsset = LinuxSandbox.hasBundledAsset(app)
            _state.update {
                it.copy(sandboxInstalledBytes = bytes, sandboxHasAsset = hasAsset)
            }
        }
    }

    /** Turns the sandbox on/off. Turning it off keeps the installed rootfs on disk. */
    fun setSandboxEnabled(enabled: Boolean) {
        saveSettings { it.copy(sandboxEnabled = enabled) }
        val s = _state.value.settings
        if (enabled && !s.sandboxDeleted) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { LinuxSandbox.ensureReady(getApplication<Application>()) }
            }
        }
        refreshSandboxInfo()
    }

    fun setSandboxIsolateSessions(isolate: Boolean) {
        LinuxSandbox.applySessionIsolation(isolate)
        saveSettings { it.copy(sandboxIsolateSessions = isolate) }
    }

    fun setShizukuShellEnabled(enabled: Boolean) {
        saveSettings { it.copy(shizukuShellEnabled = enabled) }
        if (enabled) {
            requestShizukuPermission()
        }
    }

    /** Actively probes Shizuku and requests authorization (or guides the user to open Shizuku). */
    fun requestShizukuPermission() {
        val app = getApplication<Application>()
        val st = ShizukuShell.status(app)
        when (st) {
            ShizukuShell.Status.READY -> toast("Shizuku 已授权，可直接使用")
            ShizukuShell.Status.PERMISSION_REQUIRED -> {
                val dispatched = ShizukuShell.requestPermissionIfAvailable()
                if (dispatched) {
                    toast("已发起 Shizuku 授权请求，请在弹窗中点击允许")
                } else {
                    val opened = ShizukuShell.openShizukuApp(app)
                    toast(if (opened) "已打开 Shizuku，请在应用内为 Atomind 授权" else "无法发起 Shizuku 授权，请手动打开 Shizuku 授权")
                }
            }
            ShizukuShell.Status.SERVICE_NOT_RUNNING -> {
                val opened = ShizukuShell.openShizukuApp(app)
                toast(if (opened) "Shizuku 服务未启动，已为你打开 Shizuku" else "Shizuku 服务未启动，请先启动 Shizuku")
            }
            ShizukuShell.Status.NOT_INSTALLED -> toast("未检测到 Shizuku，请先安装 Shizuku 应用")
            ShizukuShell.Status.UNAVAILABLE -> {
                val opened = ShizukuShell.openShizukuApp(app)
                toast(
                    if (opened) "当前 APK 未内置 Shizuku SDK，已打开 Shizuku（需集成 SDK 才能自动弹窗授权）"
                    else "当前 APK 未内置 Shizuku SDK，暂不支持直接弹窗授权"
                )
            }
        }
    }

    fun setSkillEnabled(id: String, enabled: Boolean) {
        skillStore.setEnabled(id, enabled)
        _state.update { it.copy(skills = skillStore.list()) }
    }

    fun saveSkill(entry: SkillEntry) {
        skillStore.save(entry)
        _state.update { it.copy(skills = skillStore.list()) }
    }

    fun deleteSkill(id: String) {
        skillStore.delete(id)
        _state.update { it.copy(skills = skillStore.list()) }
    }

    fun importSkillMarkdown(raw: String, fileName: String) {
        skillStore.importMarkdown(raw, fileName)
        _state.update { it.copy(skills = skillStore.list()) }
    }

    /**
     * Deletes filesDir/linux/rootfs to free space. Sets sandboxDeleted so ensureReady() will not
     * re-extract the bundled asset until the user explicitly restores it.
     */
    fun deleteSandboxRootfs(clearSessions: Boolean = false) {
        if (_state.value.sandboxDownloading) return
        val app = getApplication<Application>()
        _state.update { it.copy(sandboxDownloading = true, sandboxError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                LinuxSandbox.deleteRootfs(app, clearSessions)
                saveSettings { it.copy(sandboxDeleted = true) }
                _state.update { it.copy(sandboxDownloading = false, sandboxProgress = 0) }
                toast(app.getString(R.string.sandbox_deleted_toast))
            } catch (cancel: CancellationException) {
                _state.update { it.copy(sandboxDownloading = false, sandboxProgress = 0) }
                throw cancel
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        sandboxDownloading = false,
                        sandboxError = e.message ?: e.javaClass.simpleName
                    )
                }
            } finally {
                refreshSandboxInfo()
            }
        }
    }

    /** Downloads the rootfs from the configured URL and installs it. */
    fun downloadSandboxRootfs() {
        if (_state.value.sandboxDownloading) return
        val app = getApplication<Application>()
        val url = _state.value.settings.sandboxRootfsUrl.trim()
        if (url.isEmpty()) {
            _state.update { it.copy(sandboxError = app.getString(R.string.sandbox_error_url_empty)) }
            return
        }
        sandboxJob?.cancel()
        _state.update {
            it.copy(
                sandboxDownloading = true,
                sandboxProgress = 0,
                sandboxError = null
            )
        }
        sandboxJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val res = LinuxSandbox.installFromRemote(app, url) { pct ->
                    _state.update { it.copy(sandboxProgress = pct.coerceIn(0, 100)) }
                }
                if (res.isSuccess) {
                    saveSettings { it.copy(sandboxDeleted = false) }
                    _state.update { it.copy(sandboxDownloading = false, sandboxProgress = 100) }
                    toast(app.getString(R.string.sandbox_restored_toast))
                } else {
                    val msg = res.exceptionOrNull()?.message ?: app.getString(R.string.sandbox_error_download_failed)
                    _state.update {
                        it.copy(sandboxDownloading = false, sandboxError = msg)
                    }
                }
            } catch (cancel: CancellationException) {
                _state.update { it.copy(sandboxDownloading = false, sandboxProgress = 0) }
                throw cancel
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        sandboxDownloading = false,
                        sandboxError = e.message ?: e.javaClass.simpleName
                    )
                }
            } finally {
                refreshSandboxInfo()
            }
        }
    }

    /** Restores the rootfs from the APK-bundled asset (no network needed). */
    fun restoreBundledSandbox() {
        if (_state.value.sandboxDownloading) return
        val app = getApplication<Application>()
        sandboxJob?.cancel()
        _state.update {
            it.copy(sandboxDownloading = true, sandboxProgress = 0, sandboxError = null)
        }
        sandboxJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val res = LinuxSandbox.installFromAsset(app)
                if (res.isSuccess) {
                    saveSettings { it.copy(sandboxDeleted = false) }
                    _state.update { it.copy(sandboxDownloading = false, sandboxProgress = 100) }
                    toast(app.getString(R.string.sandbox_restored_toast))
                } else {
                    val msg = res.exceptionOrNull()?.message ?: app.getString(R.string.sandbox_error_restore_failed)
                    _state.update {
                        it.copy(sandboxDownloading = false, sandboxError = msg)
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        sandboxDownloading = false,
                        sandboxError = e.message ?: e.javaClass.simpleName
                    )
                }
            } finally {
                refreshSandboxInfo()
            }
        }
    }

    /** Saves the custom download URL for restoring the rootfs. */
    fun setSandboxRootfsUrl(url: String) {
        saveSettings { it.copy(sandboxRootfsUrl = url.trim()) }
    }

    // --------------------------------------------------------- RP / SillyTavern module

    fun reloadRp() {
        viewModelScope.launch {
            val s = _state.value.settings
            val (cards, books) = withContext(Dispatchers.IO) {
                if (!s.rpUninstalled) rpStore.listCards() to rpStore.listWorldBooks()
                else emptyList<CharacterCard>() to emptyList<WorldBook>()
            }
            _state.update { it.copy(rpCards = cards, rpWorldBooks = books) }
        }
    }

    fun setRpEnabled(enabled: Boolean) {
        saveSettings { it.copy(rpEnabled = enabled, rpUninstalled = if (enabled) false else it.rpUninstalled) }
        if (enabled) reloadRp()
    }

    fun uninstallRpModule() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { java.io.File(getApplication<Application>().filesDir, "rp").deleteRecursively() }
            }
            saveSettings { it.copy(rpEnabled = false, rpUninstalled = true) }
            _state.update { it.copy(rpCards = emptyList(), rpWorldBooks = emptyList()) }
        }
    }

    fun importParsedRpCard(parsed: ParsedCard, @Suppress("UNUSED_PARAMETER") fileName: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                var card = parsed.card
                if (parsed.avatarBytes != null) {
                    val avatarPath = rpStore.saveAvatar(card.id, parsed.avatarBytes)
                    card = card.copy(avatarPath = avatarPath)
                }
                val book = parsed.embeddedBook
                if (book != null) {
                    rpStore.saveWorldBook(book)
                    if (card.worldBookId.isNullOrBlank()) card = card.copy(worldBookId = book.id)
                }
                rpStore.saveCard(card)
            }
            reloadRp()
        }
    }

    fun importParsedWorldBook(book: WorldBook, @Suppress("UNUSED_PARAMETER") fileName: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { rpStore.saveWorldBook(book) }
            reloadRp()
        }
    }

    fun saveRpCard(card: CharacterCard) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { rpStore.saveCard(card) }
            reloadRp()
        }
    }

    fun deleteRpCard(card: CharacterCard) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (card.avatarPath.isNotBlank()) rpStore.deleteAvatar(card.avatarPath)
                rpStore.deleteCard(card.id)
            }
            reloadRp()
        }
    }

    fun saveRpWorldBook(book: WorldBook) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { rpStore.saveWorldBook(book) }
            reloadRp()
        }
    }

    fun deleteRpWorldBook(book: WorldBook) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { rpStore.deleteWorldBook(book.id) }
            reloadRp()
        }
    }

    fun startChatWithRpCard(card: CharacterCard) {
        val st = _state.value
        val provider = st.settings.providers.firstOrNull { it.id == st.settings.activeProviderId }
            ?: st.settings.providers.firstOrNull()
        val model = provider?.let { p ->
            val usable = st.modelsByProvider[p.id].orEmpty()
            usable.firstOrNull { it.id == st.settings.activeModelId && it.providerId == p.id }
                ?: usable.firstOrNull()
        }
        val now = System.currentTimeMillis()
        val nick = st.settings.userNickname.ifBlank { "User" }
        val greeting = card.firstMessage.trim()
            .replace("{{char}}", card.name, ignoreCase = true)
            .replace("{{user}}", nick, ignoreCase = true)
        val initialMessages = if (greeting.isNotBlank()) {
            listOf(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = Role.ASSISTANT,
                    text = greeting,
                    createdAt = now
                )
            )
        } else emptyList()
        val conv = Conversation(
            id = UUID.randomUUID().toString(),
            title = card.name,
            createdAt = now,
            updatedAt = now,
            providerId = provider?.id.orEmpty(),
            modelId = model?.id.orEmpty(),
            systemPrompt = card.buildSystemPrompt(nick),
            systemPromptEnabled = true,
            effortId = chooseEffort(st.settings.activeEffortId.ifBlank { null }, model),
            webSearch = false,
            mode = "chat",
            messages = initialMessages,
            worldBookId = card.worldBookId?.takeIf { it.isNotBlank() },
            rpCardId = card.id
        )
        if (!st.settings.incognito) {
            conversationStore.save(conv)
        }
        val allSummaries = if (st.settings.incognito) emptyList() else conversationStore.list()
        _state.update {
            it.copy(
                conversation = conv,
                summaries = if (st.settings.incognito) it.summaries else allSummaries.filter { s -> s.rpCardId.isNullOrBlank() },
                rpSummaries = if (st.settings.incognito) it.rpSummaries else allSummaries.filter { s -> !s.rpCardId.isNullOrBlank() },
                screen = Screen.Chat
            )
        }
    }

    fun setSearchCount(count: Int) {
        saveSettings { it.copy(searchCount = count.coerceIn(1, 50)) }
    }

    // ------------------------------------------------------------ search route

    fun setSearchRoute(route: String) {
        val next = when (route) {
            "deepseek", "bocha", "tavily", "serper", "brave", "exa", "zhipu", "jina", "searxng", "custom" -> route
            else -> "bing_free"
        }
        saveSettings { it.copy(searchRoute = next) }
        _state.update { it.copy(searchTestResult = null, searchTestOk = null) }
    }

    fun setSearchBaseUrl(url: String) {
        saveSettings { it.copy(searchBaseUrl = url.trim()) }
        _state.update { it.copy(searchTestResult = null, searchTestOk = null) }
    }

    fun setSearchApiKey(key: String) {
        saveSettings { it.copy(searchApiKey = key.trim()) }
        _state.update { it.copy(searchTestResult = null, searchTestOk = null) }
    }

    /** Runs one web search with the current settings so the user can verify the route. */
    fun testSearch(query: String = "DeepSeek") {
        if (_state.value.searchTesting) return
        val settings = _state.value.settings
        if (settings.searchRoute == "deepseek" && DeepSeekSearch.target(settings) == null) {
            _state.update {
                it.copy(
                    searchTestResult = getApplication<Application>().getString(R.string.search_test_no_key),
                    searchTestOk = false
                )
            }
            return
        }
        _state.update { it.copy(searchTesting = true, searchTestResult = null, searchTestOk = null) }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val result = runCatching {
                if (settings.searchRoute == "deepseek") {
                    val target = DeepSeekSearch.target(settings) ?: error("missing key")
                    DeepSeekSearch.search(
                        target = target,
                        query = query,
                        count = 3,
                        needContent = false
                    )
                } else if (settings.searchRoute == "bing_free") {
                    BingFreeSearch.search(query = query, count = 3)
                } else {
                    MultiSearchClient.search(
                        route = settings.searchRoute,
                        baseUrl = settings.searchBaseUrl,
                        apiKey = settings.searchApiKey,
                        query = query,
                        count = 3
                    )
                }
            }
            _state.update { st ->
                result.fold(
                    onSuccess = { hits ->
                        st.copy(
                            searchTesting = false,
                            searchTestOk = true,
                            searchTestResult = app.getString(R.string.search_test_ok_fmt, hits.size)
                        )
                    },
                    onFailure = { err ->
                        st.copy(
                            searchTesting = false,
                            searchTestOk = false,
                            searchTestResult = app.getString(
                                R.string.search_test_failed_fmt,
                                err.message?.take(120) ?: err.javaClass.simpleName
                            )
                        )
                    }
                )
            }
        }
    }

    // ------------------------------------------------------------ ASR route

    fun setAsrRoute(route: String) {
        saveSettings { it.copy(asrRoute = AsrClient.normalizeRoute(route)) }
    }

    fun setAsrBaseUrl(url: String) {
        saveSettings { it.copy(asrBaseUrl = url.trim()) }
    }

    fun setAsrApiKey(key: String) {
        saveSettings { it.copy(asrApiKey = key.trim()) }
    }

    fun setAsrModel(model: String) {
        saveSettings { it.copy(asrModel = model.trim()) }
    }

    fun setTtsVoice(voice: String) {
        saveSettings { it.copy(ttsVoice = if (voice == "tide") "tide" else "stella") }
    }

    fun setTtsRoute(route: String) {
        saveSettings {
            it.copy(ttsRoute = when (route) {
                "local" -> "local"
                "qwen" -> "qwen"
                else -> "deepseek"
            })
        }
        clearTtsCaches()
    }

    private fun clearTtsCaches() {
        LocalTts.clearCache(getApplication<Application>().cacheDir)
        QwenTts.clearCache(getApplication<Application>().cacheDir)
    }

    fun setLocalTtsBaseUrl(url: String) {
        saveSettings { it.copy(localTtsBaseUrl = url.trim()) }
        clearTtsCaches()
    }

    fun setLocalTtsModel(model: String) {
        saveSettings { it.copy(localTtsModel = model.trim()) }
        clearTtsCaches()
    }

    fun setLocalTtsVoice(voice: String) {
        saveSettings { it.copy(localTtsVoice = voice.trim()) }
        clearTtsCaches()
    }

    fun setTtsSkipParentheses(enabled: Boolean) {
        saveSettings { it.copy(ttsSkipParentheses = enabled) }
    }

    fun setQwenTtsApiKey(key: String) {
        saveSettings { it.copy(qwenTtsApiKey = key) }
    }

    fun setQwenTtsBaseUrl(url: String) {
        saveSettings { it.copy(qwenTtsBaseUrl = url.trim()) }
        QwenTts.clearCache(getApplication<Application>().cacheDir)
    }

    fun setQwenTtsModel(model: String) {
        saveSettings { s ->
            val preset = s.qwenTtsVoices.firstOrNull { it.model == model }
            s.copy(
                qwenTtsModel = model,
                qwenTtsVoice = preset?.voiceId
                    ?: if (model == "qwen-audio-3.1-tts-flash") defaultQwenVoice else "longanhuan_v3.1"
            )
        }
        QwenTts.clearCache(getApplication<Application>().cacheDir)
    }

    fun setQwenTtsVoice(voice: String) {
        saveSettings { it.copy(qwenTtsVoice = voice) }
        QwenTts.clearCache(getApplication<Application>().cacheDir)
    }

    fun setQwenTtsEmotion(emotion: String) {
        val instruction = when (emotion) {
            "happy" -> "请用开心、轻快的语气说。"
            "sad" -> "请用悲伤、低落的语气说。"
            "angry" -> "请用愤怒、严厉的语气说。"
            "gentle" -> "请用温柔、轻柔的语气说。"
            "excited" -> "请用兴奋、有活力的语气说。"
            "custom" -> _state.value.settings.qwenTtsInstruction
            else -> ""
        }
        saveSettings {
            it.copy(
                qwenTtsEmotion = emotion,
                qwenTtsInstruction = if (emotion == "auto") "" else instruction
            )
        }
        QwenTts.clearCache(getApplication<Application>().cacheDir)
    }

    fun setQwenTtsInstruction(text: String) {
        saveSettings { it.copy(qwenTtsInstruction = text) }
        QwenTts.clearCache(getApplication<Application>().cacheDir)
    }

    fun setQwenTtsRate(value: Float) {
        saveSettings { it.copy(qwenTtsRate = value.coerceIn(0.5f, 2.0f)) }
        QwenTts.clearCache(getApplication<Application>().cacheDir)
    }

    fun setQwenTtsPitch(value: Float) {
        saveSettings { it.copy(qwenTtsPitch = value.coerceIn(0.5f, 2.0f)) }
        QwenTts.clearCache(getApplication<Application>().cacheDir)
    }

    fun setQwenTtsVolume(value: Int) {
        saveSettings { it.copy(qwenTtsVolume = value.coerceIn(0, 100)) }
        QwenTts.clearCache(getApplication<Application>().cacheDir)
    }

    fun setQwenTtsStream(enabled: Boolean) {
        saveSettings { it.copy(qwenTtsStream = enabled) }
    }

    fun setModelEfforts(providerId: String, modelId: String, efforts: List<String>) {
        val cleaned = efforts.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        saveSettings { s ->
            val key = "$providerId/$modelId"
            s.copy(modelEfforts = if (cleaned.isEmpty()) s.modelEfforts - key else s.modelEfforts + (key to cleaned))
        }
        // The picker reads ModelInfo.efforts, so refresh the cached capability view.
        val models = _state.value.modelsByProvider[providerId].orEmpty()
        if (models.isNotEmpty()) {
            _state.update { st ->
                st.copy(modelsByProvider = st.modelsByProvider + (providerId to models.map { m ->
                    if (m.id == modelId) m.copy(efforts = (m.efforts + cleaned).distinct()) else m
                }))
            }
        }
    }

    fun deleteTtsVoice(preset: TtsVoicePreset) {
        saveSettings { s ->
            s.copy(
                qwenTtsVoices = s.qwenTtsVoices.filterNot { it.id == preset.id },
                qwenTtsVoice = if (s.qwenTtsVoice == preset.voiceId) defaultQwenVoice else s.qwenTtsVoice
            )
        }
    }

    fun enrollTtsVoice(uri: Uri, name: String) {
        val st = _state.value
        if (st.ttsEnrollStatus != null) return
        val settings = st.settings
        if (settings.qwenTtsApiKey.isBlank()) {
            toast("Qwen TTS API key is empty")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(ttsEnrollStatus = "reading audio…") }
            val result = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Cannot read audio file")
                }
                if (bytes.size > 10 * 1024 * 1024) error("Audio file exceeds 10 MB")
                val resolver = getApplication<Application>().contentResolver
                val durationMs = runCatching {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(getApplication<Application>(), uri)
                        mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } finally {
                        runCatching { mmr.release() }
                    }
                }.getOrDefault(0L)
                if (durationMs > 60_000L) error("Reference audio must be 60 seconds or shorter")
                val mime = resolver.getType(uri)?.takeIf { it.startsWith("audio/") } ?: "audio/wav"
                val model = settings.qwenTtsModel
                val prefix = (name.ifBlank { "voice" }.filter { it.isLetterOrDigit() || it == '_' }).take(24)
                    .ifBlank { "voice" }
                withContext(Dispatchers.IO) {
                    QwenTts.enrollVoice(
                        apiKey = settings.qwenTtsApiKey,
                        baseUrl = settings.qwenTtsBaseUrl,
                        targetModel = model,
                        prefix = prefix,
                        audioBytes = bytes,
                        mime = mime
                    ) { status ->
                        _state.update { it.copy(ttsEnrollStatus = status) }
                    }
                }
            }
            result.onSuccess { voiceId ->
                val preset = TtsVoicePreset(
                    id = UUID.randomUUID().toString(),
                    name = name.trim().ifBlank { "voice" },
                    model = settings.qwenTtsModel,
                    voiceId = voiceId,
                    createdAt = System.currentTimeMillis()
                )
                saveSettings { s ->
                    s.copy(
                        qwenTtsVoices = s.qwenTtsVoices + preset,
                        qwenTtsVoice = voiceId,
                        ttsRoute = "qwen"
                    )
                }
                _state.update { it.copy(ttsEnrollStatus = null) }
                toast("Voice created: ${preset.name}")
            }.onFailure { e ->
                _state.update { it.copy(ttsEnrollStatus = null) }
                toast("Voice enrollment failed: ${e.message?.take(120) ?: "unknown"}")
            }
        }
    }

    /** Starts a voice note; false when the microphone could not be opened. */
    fun startVoiceRecording(): Boolean {
        if (_state.value.recording) return true
        if (AsrClient.target(_state.value.settings) == null) {
            toast(getApplication<Application>().getString(R.string.asr_not_configured_toast))
            return false
        }
        val file = File(File(getApplication<Application>().cacheDir, "voice").apply { mkdirs() },
            "note-${System.currentTimeMillis()}.wav")
        val recorder = wavRecorder ?: WavRecorder(file).also { wavRecorder = it }
        val ok = runCatching { recorder.start() }.getOrDefault(false)
        if (!ok) {
            toast(getApplication<Application>().getString(R.string.voice_error))
            return false
        }
        _state.update { it.copy(recording = true) }
        return true
    }

    /** Stops recording and sends the WAV to the configured ASR route; the transcript lands in the draft. */
    fun stopVoiceAndTranscribe() {
        val recorder = wavRecorder ?: return
        val file = runCatching { recorder.stop() }.getOrNull()
        wavRecorder = null
        _state.update { it.copy(recording = false) }
        if (file == null) {
            toast(getApplication<Application>().getString(R.string.voice_error))
            return
        }
        val target = AsrClient.target(_state.value.settings)
        if (target == null) {
            toast(getApplication<Application>().getString(R.string.asr_not_configured_toast))
            file.delete()
            return
        }
        _state.update { it.copy(transcribing = true) }
        viewModelScope.launch {
            val result = runCatching { AsrClient.transcribe(target, file) }
            file.delete()
            _state.update { it.copy(transcribing = false) }
            val text = result.getOrNull()?.trim().orEmpty()
            if (result.isFailure || text.isBlank()) {
                val detail = result.exceptionOrNull()?.message?.take(80)
                val msg = getApplication<Application>().getString(R.string.voice_error) +
                    if (detail.isNullOrBlank()) "" else ": $detail"
                toast(msg)
                return@launch
            }
            _state.update { it.copy(voiceTranscript = text) }
        }
    }

    /** 0..1 input level of the microphone, used for the live meter in the composer. */
    fun voiceLevel(): Float = wavRecorder?.amplitude ?: 0f

    /** The chat screen appends the latest transcript to its draft, then clears it here. */
    fun consumeVoiceTranscript() {
        _state.update { it.copy(voiceTranscript = null) }
    }

    fun cancelVoiceRecording() {
        wavRecorder?.cancel()
        wavRecorder = null
        _state.update { it.copy(recording = false, transcribing = false) }
    }

    /** Streams a reply through DeepSeek TTS and plays it while it is still being generated. */
    fun speakDeepSeek(id: String, text: String) {
        if (text.isBlank()) return
        if (_state.value.ttsPlayingId == id || _state.value.ttsLoadingId == id) {
            stopDeepSeekSpeech()
            return
        }
        val target = DeepSeekAudio.target(_state.value.settings)
        if (target == null) {
            toast(getApplication<Application>().getString(R.string.voice_no_key))
            return
        }
        val voice = _state.value.settings.ttsVoice
        stopDeepSeekSpeech()
        _state.update { it.copy(ttsLoadingId = id) }
        ttsJob = viewModelScope.launch {
            val result = runCatching {
                DeepSeekAudio.streamSpeech(target, text, voice) {
                    _state.update { it.copy(ttsLoadingId = null, ttsPlayingId = id) }
                }
            }
            if (result.isFailure) {
                val error = result.exceptionOrNull()
                _state.update { it.copy(ttsLoadingId = null, ttsPlayingId = null) }
                val app = getApplication<Application>()
                toast(app.getString(R.string.tts_error) + ": " + (error?.message ?: "").take(80))
            } else {
                _state.update { it.copy(ttsLoadingId = null, ttsPlayingId = null) }
            }
        }
    }

    /** Routes the reply TTS button through the selected provider. */
    fun speakMessageTts(id: String, text: String) {
        val spoken = ttsText(text)
        if (spoken.isBlank()) return
        when (_state.value.settings.ttsRoute) {
            "local" -> speakLocalTts(id, spoken)
            "qwen" -> speakQwenTts(id, spoken)
            else -> speakDeepSeek(id, spoken)
        }
    }

    /**
     * TTS should not read fenced code blocks. Keep prose and inline code, replace each fenced
     * block (closed or still open) with one short receipt. Optionally drop closed （…）/(…) groups.
     */
    private fun ttsText(input: String): String {
        var text = input
        text = text.replace(Regex("(?s)```.*?```"), "\n（代码块已跳过）\n")
        text = text.replace(Regex("(?s)~~~.*?~~~"), "\n（代码块已跳过）\n")
        text = text.replace(Regex("(?s)```[\\s\\S]*"), "\n（代码块已跳过）")
        text = text.replace(Regex("(?s)~~~[\\s\\S]*"), "\n（代码块已跳过）")
        if (_state.value.settings.ttsSkipParentheses) {
            val full = Regex("（[^（）]*）")
            val half = Regex("\\([^()]*\\)")
            repeat(3) { text = text.replace(full, "") }
            repeat(3) { text = text.replace(half, "") }
        }
        return text.trim()
    }

    private fun speakQwenTts(id: String, text: String) {
        if (text.isBlank()) return
        if (_state.value.ttsPlayingId == id || _state.value.ttsLoadingId == id) {
            stopDeepSeekSpeech()
            return
        }
        val settings = _state.value.settings
        if (settings.qwenTtsApiKey.isBlank()) {
            toast("Qwen TTS API key is empty")
            return
        }
        val autoEmotion = settings.qwenTtsEmotion == "auto"
        val messageInstruction = _state.value.conversation?.messages
            ?.firstOrNull { it.id == id }?.voiceInstruction.orEmpty()
        val instruction = if (autoEmotion) messageInstruction else settings.qwenTtsInstruction
        android.util.Log.d("AtomindTTS", "speakQwen id=$id chars=${text.length} route=${settings.ttsRoute} jobActive=${ttsJob?.isActive}")
        stopDeepSeekSpeech()
        _state.update { it.copy(ttsLoadingId = id) }
        ttsJob = viewModelScope.launch {
            android.util.Log.d("AtomindTTS", "qwen job begin id=$id")
            var first = true
            val result = runCatching {
                QwenTts.streamWavs(
                    config = QwenTts.Config(
                        apiKey = settings.qwenTtsApiKey,
                        baseUrl = settings.qwenTtsBaseUrl,
                        model = settings.qwenTtsModel,
                        voice = settings.qwenTtsVoice,
                        instruction = instruction,
                        rate = settings.qwenTtsRate,
                        pitch = settings.qwenTtsPitch,
                        volume = settings.qwenTtsVolume,
                        stream = settings.qwenTtsStream
                    ),
                    text = text,
                    cacheDir = getApplication<Application>().cacheDir
                ).buffer().collect { file ->
                    if (first) {
                        first = false
                        _state.update { it.copy(ttsLoadingId = null, ttsPlayingId = id) }
                    }
                    android.util.Log.d("AtomindTTS", "qwen play file=${file.name} bytes=${file.length()}")
                    playLocalFile(file)
                }
            }
            _state.update { it.copy(ttsLoadingId = null, ttsPlayingId = null) }
            if (result.isFailure) {
                val error = result.exceptionOrNull()
                if (error is CancellationException) return@launch
                toast(getApplication<Application>().getString(R.string.tts_error) + ": " + (error?.message ?: "").take(120))
            }
        }
    }

    private fun speakLocalTts(id: String, text: String) {
        if (text.isBlank()) return
        if (_state.value.ttsPlayingId == id || _state.value.ttsLoadingId == id) {
            stopDeepSeekSpeech()
            return
        }
        val settings = _state.value.settings
        val baseUrl = settings.localTtsBaseUrl.trim()
        if (baseUrl.isBlank()) {
            toast("Local TTS URL is empty")
            return
        }
        android.util.Log.d("AtomindTTS", "speakLocal route=local base=$baseUrl chars=${text.length}")
        stopDeepSeekSpeech()
        _state.update { it.copy(ttsLoadingId = id) }
        ttsJob = viewModelScope.launch {
            var first = true
            val result = runCatching {
                LocalTts.streamWavs(
                    config = LocalTts.Config(
                        baseUrl = baseUrl,
                        model = settings.localTtsModel,
                        voice = settings.localTtsVoice
                    ),
                    text = text,
                    cacheDir = getApplication<Application>().cacheDir
                ).buffer().collect { file ->
                    if (first) {
                        first = false
                        _state.update { it.copy(ttsLoadingId = null, ttsPlayingId = id) }
                    }
                    android.util.Log.d("AtomindTTS", "play file=${file.name} bytes=${file.length()}")
                    playLocalFile(file)
                }
            }
            _state.update { it.copy(ttsLoadingId = null, ttsPlayingId = null) }
            if (result.isFailure) {
                val error = result.exceptionOrNull()
                if (error is CancellationException) return@launch
                toast(getApplication<Application>().getString(R.string.tts_error) + ": " + (error?.message ?: "").take(80))
            }
        }
    }

    private suspend fun playLocalFile(file: File) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<Unit> { continuation ->
            val player = MediaPlayer()
            localTtsPlayer = player
            var finished = false
            fun finish(error: Throwable?) {
                if (finished) return
                finished = true
                if (localTtsPlayer === player) localTtsPlayer = null
                runCatching { player.release() }
                if (continuation.isActive) {
                    if (error == null) continuation.resume(Unit)
                    else continuation.resumeWithException(error)
                }
            }
            continuation.invokeOnCancellation {
                if (localTtsPlayer === player) localTtsPlayer = null
                runCatching { player.release() }
            }
            try {
                android.util.Log.d("AtomindTTS", "MediaPlayer prepare ${file.absolutePath}")
                player.setDataSource(file.absolutePath)
                player.setOnCompletionListener { finish(null) }
                player.setOnErrorListener { _, _, _ ->
                    finish(IllegalStateException("MediaPlayer error"))
                    true
                }
                player.prepare()
                player.start()
                android.util.Log.d("AtomindTTS", "MediaPlayer started")
            } catch (error: Exception) {
                android.util.Log.w("AtomindTTS", "MediaPlayer error", error)
                finish(error)
            }
        }
    }

    fun stopDeepSeekSpeech() {
        ttsJob?.cancel()
        ttsJob = null
        localTtsPlayer?.let { player ->
            runCatching { player.stop() }
            runCatching { player.release() }
        }
        localTtsPlayer = null
        LocalTts.cancel()
        QwenTts.cancel()
        DeepSeekAudio.stopStreaming()
        _state.update { it.copy(ttsPlayingId = null, ttsLoadingId = null) }
    }

    fun send(text: String) {
        val st = _state.value
        val conv = st.conversation ?: return
        if (st.generating) return
        // Slash commands are handled before any message is created: they never reach the model
        // as chat text, never flip `generating`, and work regardless of `autoCompact`.
        val command = text.trim().lowercase()
        if (command == "/compact" || command == "/reset") {
            if (commandJob?.isActive == true) {
                toast(
                    getApplication<Application>().getString(
                        if (command == "/compact") R.string.cmd_compact_running else R.string.cmd_reset_running
                    )
                )
                return
            }
            commandJob = viewModelScope.launch(Dispatchers.IO) {
                try {
                    if (command == "/compact") runCompactCommand() else runResetCommand()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    toast(error.message?.takeIf { it.isNotBlank() } ?: "Command failed")
                } finally {
                    _state.update { it.copy(agentStatus = null) }
                }
            }
            return
        }
        val provider = st.settings.providers.firstOrNull { it.id == conv.providerId }
        val pinned = st.settings.pinnedModels[conv.providerId]
        val model = st.modelsByProvider[conv.providerId]?.firstOrNull { it.id == conv.modelId }
            ?: st.modelsByProvider[conv.providerId]?.firstOrNull { pinned != null && it.id == pinned }
        if (provider == null || model == null) {
            toast("Pick a model first")
            return
        }
        val trimmed = text.trim()
        if (trimmed.isEmpty() && st.pending.isEmpty()) return

        val now = System.currentTimeMillis()
        val pendingSnapshot = st.pending
        val userMessage = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = Role.USER,
            text = trimmed,
            attachments = pendingSnapshot,
            createdAt = now
        )
        val assistant = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = Role.ASSISTANT,
            text = "",
            createdAt = now + 1,
            modelId = model.id
        )
        // The title is filled in by a tiny follow-up request once the first reply lands, so the
        // drawer shows an AI-written summary instead of echoing the first user message.
        val next = conv.copy(
            messages = conv.messages + userMessage + assistant,
            updatedAt = now
        )
        _state.update { it.copy(conversation = next, pending = emptyList()) }
        edits.clear()
        persist(force = true)
        // Start streaming the conversation title immediately on the first user message (Claude-style).
        maybeAutoTitle(next.id, provider, model)
        if (pendingSnapshot.isNotEmpty()) {
            // Stage uploaded attachments into this conversation's isolated /workspace/uploads/ before streaming.
            val app = getApplication<Application>()
            viewModelScope.launch {
                val staged = pendingSnapshot.map { att ->
                    if (att.sandboxPath != null) att
                    else {
                        val guest = LinuxSandbox.stageAttachment(
                            context = app,
                            conversationId = next.id,
                            createdAt = next.createdAt,
                            sourcePath = att.path,
                            displayName = att.name
                        )
                        if (guest != null) att.copy(sandboxPath = guest) else att
                    }
                }
                val updatedConv = if (staged != pendingSnapshot) {
                    val updatedMsg = userMessage.copy(attachments = staged)
                    val c = next.copy(
                        messages = next.messages.map { if (it.id == userMessage.id) updatedMsg else it }
                    )
                    _state.update { stNow ->
                        if (stNow.conversation?.id == c.id) stNow.copy(conversation = c) else stNow
                    }
                    persist(force = true)
                    c
                } else next
                stream(updatedConv, provider, model, assistant.id)
            }
        } else {
            stream(next, provider, model, assistant.id)
        }
    }

    fun regenerate() {
        val conv = _state.value.conversation ?: return
        val lastAssistant = conv.messages.lastOrNull { it.role == Role.ASSISTANT } ?: run {
            toast("Nothing to regenerate")
            return
        }
        regenerateMessage(lastAssistant.id)
    }

    /**
     * Regenerates one specific reply. Everything after it stays in the transcript untouched, but the
     * request only carries the history up to the prompt that produced this reply, so the model never
     * sees the later turns.
     */
    fun regenerateMessage(id: String) {
        val st = _state.value
        val conv = st.conversation ?: return
        if (st.generating) return
        val targetIndex = conv.messages.indexOfFirst { it.id == id }
        if (targetIndex < 0 || conv.messages[targetIndex].role != Role.ASSISTANT) {
            toast("Nothing to regenerate")
            return
        }
        val provider = st.settings.providers.firstOrNull { it.id == conv.providerId } ?: return
        val pinned = st.settings.pinnedModels[conv.providerId]
        val model = st.modelsByProvider[conv.providerId]?.firstOrNull { it.id == conv.modelId }
            ?: st.modelsByProvider[conv.providerId]?.firstOrNull { pinned != null && it.id == pinned } ?: return
        val old = conv.messages[targetIndex]
        val base = (if (old.variants.isEmpty()) listOf(old.text) else old.variants).toMutableList()
        if (base.isEmpty()) base.add("")
        base[old.variantIndex.coerceIn(0, base.lastIndex)] = old.text
        val variants = listOf("") + base
        val fresh = old.copy(
            text = "",
            createdAt = System.currentTimeMillis(),
            reasoning = null,
            usage = null,
            stopped = false,
            error = null,
            originalText = null,
            edited = false,
            variants = variants,
            variantIndex = 0,
            modelId = model.id
        )
        val messages = conv.messages.toMutableList()
        messages[targetIndex] = fresh
        val next = conv.copy(messages = messages, updatedAt = System.currentTimeMillis())
        _state.update { it.copy(conversation = next) }
        persist(force = true)
        stream(next, provider, model, fresh.id, historyLimit = targetIndex)
    }

    /** Switches an assistant message to another take, saving the one being replaced first. */
    fun switchVariant(id: String, index: Int) {
        val conv = _state.value.conversation ?: return
        val message = conv.messages.firstOrNull { it.id == id } ?: return
        if (message.variants.isEmpty()) return
        val variants = message.variants.toMutableList()
        variants[message.variantIndex.coerceIn(0, variants.lastIndex)] = message.text
        val target = variants.getOrNull(index) ?: return
        val messages = conv.messages.map {
            if (it.id == id) it.copy(text = target, variants = variants, variantIndex = index) else it
        }
        _state.update { it.copy(conversation = conv.copy(messages = messages)) }
        persist(force = true)
    }

    fun stop() {
        val conv = _state.value.conversation
        val assistant = conv?.messages?.lastOrNull { it.role == Role.ASSISTANT }
        if (assistant != null) {
            updateMessage(assistant.id) { it.copy(stopped = true) }
        }
        genJob?.cancel()
        commandJob?.cancel()
        tts.stop()
        _state.update { it.copy(generating = false, searchStatus = null, agentStatus = null) }
        persist(force = true)
    }

    fun editMessage(id: String, newText: String) {
        val conv = _state.value.conversation ?: return
        val target = conv.messages.firstOrNull { it.id == id } ?: return
        val original = target.originalText ?: target.text
        updateMessage(id) {
            it.copy(text = newText, originalText = original, edited = true)
        }
        persist(force = true)
    }

    fun restoreMessage(id: String) {
        val conv = _state.value.conversation ?: return
        val target = conv.messages.firstOrNull { it.id == id } ?: return
        val original = target.originalText ?: return
        updateMessage(id) { it.copy(text = original, edited = false, originalText = null) }
        persist(force = true)
    }

    /**
     * True rewind: drop this message and everything after it, both on screen and in the context
     * sent to the model. Used by the 撤回 action so a retracted question also removes the answer.
     */
    fun rewindFrom(id: String) {
        val conv = _state.value.conversation ?: return
        val index = conv.messages.indexOfFirst { it.id == id }
        if (index < 0) return
        conv.messages.drop(index).forEach { message ->
            message.attachments.forEach { attachments.delete(it) }
        }
        _state.update { st ->
            st.copy(
                conversation = st.conversation?.copy(
                    messages = st.conversation.messages.take(index),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        persist(force = true)
    }

    fun toggleExcluded(id: String) {
        updateMessage(id) { it.copy(excluded = !it.excluded) }
        persist(force = true)
    }

    fun deleteMessage(id: String) {
        mutate { conv ->
            val target = conv.messages.firstOrNull { it.id == id }
            if (target != null) target.attachments.forEach { attachments.delete(it) }
            conv.copy(messages = conv.messages.filterNot { it.id == id }, updatedAt = System.currentTimeMillis())
        }
        persist(force = true)
    }

    fun copyToClipboard(text: String) {
        val ctx = getApplication<Application>()
        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("Atomind", text))
        toast(ctx.getString(R.string.copied))
    }

    private fun updateMessage(id: String, block: (ChatMessage) -> ChatMessage) {
        mutate { conv ->
            conv.copy(messages = conv.messages.map { if (it.id == id) block(it) else it })
        }
    }

    // -------------------------------------------------------------- stream

    private fun hasSearchHistory(conversation: Conversation): Boolean =
        conversation.messages.any { m ->
            !m.searchResults.isNullOrBlank() ||
                (m.role == Role.TOOL && (
                    m.toolName == "web_search" ||
                        m.text.startsWith("[1]") ||
                        (m.text.contains("http://") || m.text.contains("https://"))
                    ))
        }

    /**
     * Past-search retrieval tool. It deliberately reads only search results already stored in the
     * conversation, so it keeps working after the web-search toggle is turned off and never makes
     * a new network request.
     */
    private fun searchHistory(conversation: Conversation, query: String): String {
        val terms = query.lowercase().split(Regex("\\s+"))
            .filter { it.length >= 2 }
        val candidates = conversation.messages.mapNotNull { m ->
            when {
                !m.searchResults.isNullOrBlank() -> m.searchResults
                m.role == Role.TOOL && (
                    m.toolName == "web_search" ||
                        m.text.startsWith("[1]") ||
                        m.text.contains("http://") || m.text.contains("https://")
                    ) -> m.text
                else -> null
            }?.takeIf { it.isNotBlank() }
        }
        val ranked = candidates.map { text ->
            val score = if (terms.isEmpty()) 1 else
                terms.count { text.lowercase().contains(it) }
            text to score
        }.filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(5)
        if (ranked.isEmpty()) {
            return "本会话没有找到与「$query」匹配的往期搜索结果。"
        }
        return buildString {
            append("本会话此前的搜索结果（按相关度，不是重新联网）：\n\n")
            ranked.forEachIndexed { index, (text, _) ->
                append("[").append(index + 1).append("] ")
                append(text.take(2_000))
                if (index < ranked.lastIndex) append("\n\n")
            }
        }
    }

    /**
     * Builds the wire history: skips excluded/blank/errored turns and everything already folded
     * into [Conversation.compaction], and trims old tool output down to a one-line receipt.
     */
    private fun buildTurns(
        conversation: Conversation,
        currentId: String,
        historyLimit: Int? = null
    ): List<ChatTurn> {
        val history = if (historyLimit != null) conversation.messages.take(historyLimit) else conversation.messages
        // Turning auto-compact off must stop an older auto compaction from still cutting the request,
        // but a summary the user explicitly asked for with /compact always applies.
        val foldEnd = if (compactionActive(conversation)) conversation.compaction?.throughMessageId else null
        val folded = if (foldEnd == null) emptySet() else
            (history.takeWhile { it.id != foldEnd }.map { it.id } + foldEnd).toSet()
        // Do not strip old tool protocol here when web search is off. The filter also removed
        // search_history/context_search turns, and dropping those messages mid-conversation
        // changed the first messages of every later request. A disabled web_search call is now
        // answered with a tool error by the loop instead.
        val kept = history.filterNot {
            it.excluded || it.id in folded || it.id == currentId
        }
        val mapped = kept.mapNotNull { msg ->
            when {
                msg.role == Role.SYSTEM -> null
                msg.role == Role.ASSISTANT && msg.text.isBlank() && msg.toolCalls.isNullOrBlank() -> null
                msg.role == Role.ASSISTANT && msg.error != null && msg.text.isBlank() -> null
                // Do not shorten old tool results on every request. That rewrote the first
                // messages whenever another search result arrived and invalidated the provider's
                // KV-cache prefix. Context management (auto compaction over budget) is now the
                // only place that folds old tool output away.
                else -> ChatTurn(
                    role = msg.role,
                    text = if (msg.role == Role.USER && msg.attachments.any { !it.sandboxPath.isNullOrBlank() }) {
                        val notes = msg.attachments.mapNotNull { att ->
                            val sp = att.sandboxPath?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            val sizeText = if (att.sizeBytes > 0L) ", ${FileSubmission.humanSize(att.sizeBytes)}" else ""
                            val mime = att.mimeType.ifBlank { "application/octet-stream" }
                            "[沙盒文件: $sp ($mime$sizeText)]"
                        }
                        if (notes.isEmpty()) msg.text
                        else if (msg.text.isBlank()) notes.joinToString("\n")
                        else msg.text + "\n\n" + notes.joinToString("\n")
                    } else msg.text,
                    // Only user uploads travel back to the model. Assistant attachments are
                    // delivered files (submit cards): replaying them would inline images/audio
                    // into later requests and can break text-only models.
                    attachments = if (msg.role == Role.USER) msg.attachments else emptyList(),
                    serverToolCalls = msg.serverToolCalls,
                    toolCalls = msg.toolCalls,
                    toolCallId = msg.toolCallId,
                    toolName = msg.toolName
                )
            }
        }
        val summary = if (compactionActive(conversation)) {
            conversation.compaction?.summary?.takeIf { it.isNotBlank() }
        } else null
        val settings = _state.value.settings
        val memoryActive = settings.agentMemoryEnabled && !settings.incognito
        val memorySnapshot = if (memoryActive) memoryStore.renderForPrompt() else ""
        val prefix = mutableListOf<ChatTurn>()
        if (summary != null) {
            prefix += ChatTurn(
                role = Role.USER,
                text = "${COMPACTION_PREAMBLE}\n\n<compacted-summary>\n$summary\n</compacted-summary>"
            )
        }
        // Inject the AGENTS.md-style memory snapshot ONLY on the first turn of a session
        // (no prior assistant reply yet; send() appends the first user message before calling
        // stream()) or immediately after a compaction checkpoint. Regular follow-up turns
        // omit it so dynamic memory edits never invalidate the KV-cache prefix.
        val compaction = conversation.compaction
        val checkpointMemory = if (summary != null && compaction != null) {
            val persisted = compaction.memorySnapshot
            val cached = compactedMemorySnapshots[conversation.id]
            when {
                !persisted.isNullOrBlank() -> persisted
                cached != null && cached.first == compaction.createdAt -> cached.second
                else -> memorySnapshot.also { compactedMemorySnapshots[conversation.id] = compaction.createdAt to it }
            }
        } else ""
        // Keep the session prefix stable for KV-cache reuse:
        // - After compaction: use the checkpoint-pinned memory snapshot (persisted on disk so
        //   restarting the app never changes the prefix either).
        // - Before compaction: do NOT conditionally inject/drop a memory turn based on isFirstTurn.
        val injectedMemory = when {
            summary != null -> checkpointMemory
            else -> ""
        }
        if (injectedMemory.isNotBlank()) {
            prefix += ChatTurn(
                role = Role.USER,
                text = injectedMemory
            )
        }
        return if (prefix.isEmpty()) mapped else prefix + mapped
    }

    /**
     * Escalating context management: plain truncation of tool output first, then folding the
     * oldest exchanges into a structured summary. Everything folded away is written to a local
     * index so the model can still pull a detail back via `context_search`.
     */
    private suspend fun maybeCompact(
        conversation: Conversation,
        provider: ProviderConfig,
        model: ModelInfo,
        systemPrompt: String?,
        turns: List<ChatTurn>
    ): String? {
        val settings = _state.value.settings
        if (!settings.autoCompact) return null
        val customTokens = settings.autoCompactMaxTokens
        // 0 means disabled when using fixed-token mode.
        if (settings.autoCompactMode == "tokens" && customTokens <= 0) return null
        val modelWindow = model.contextWindow?.takeIf { it > 0 } ?: 32_000
        val triggerRatio = settings.autoCompactRatio.coerceIn(0.30f, 0.95f)
        val retainRatio = settings.autoCompactRetainRatio.coerceIn(0.05f, 0.50f)
        val triggerAt = if (settings.autoCompactMode == "tokens") {
            customTokens.coerceIn(4_000, 1_000_000)
        } else {
            (modelWindow * triggerRatio).toInt().coerceAtLeast(4_000)
        }
        val budget = if (settings.autoCompactMode == "tokens") triggerAt else modelWindow
        var used = ContextBudget.estimateTokens(systemPrompt.orEmpty())
        turns.forEach { used += ContextBudget.estimateTokens(it.text) }
        _state.update { it.copy(contextUsed = used, contextLimit = budget) }
        if (used < triggerAt) return null

        val messages = conversation.messages
        val retainTokens = (triggerAt * retainRatio).toInt().coerceAtLeast(1)
        var retained = 0
        var cut = messages.size
        for (index in messages.indices.reversed()) {
            val m = messages[index]
            retained += ContextBudget.messageTokens(m) +
                ContextBudget.estimateTokens(m.reasoning.orEmpty()) +
                ContextBudget.estimateTokens(m.searchResults.orEmpty())
            cut = index
            if (retained >= retainTokens) break
        }
        // Cut only at a visible user turn. DSH adjusts a token-selected cut to a tool-pairing
        // balanced boundary; our persisted tool calls/results are always complete turns, so a
        // user boundary is the equivalent safe cut.
        while (cut > 0) {
            val m = messages[cut]
            if (m.role == Role.USER && !m.internal) break
            cut -= 1
        }
        if (cut <= 0) return null
        val prefix = messages.take(cut)
        val previous = conversation.compaction
        val alreadyFolded = if (previous != null) messages.indexOfFirst { it.id == previous.throughMessageId } else -1
        if (alreadyFolded >= cut - 1) return null

        // Only the span not folded yet needs to be indexed; re-indexing the whole prefix on every
        // compaction duplicated entries in the jsonl file.
        val newlyFoldedFrom = (alreadyFolded + 1).coerceAtLeast(0)
        val newlyFolded = if (newlyFoldedFrom < cut) messages.subList(newlyFoldedFrom, cut) else emptyList()
        // The summarizer gets plain flattened turns and NO tools: a tool_calls/tool result pair
        // without a matching tools declaration makes the provider reject the request.
        val foldedTurns = newlyFolded.mapNotNull { wireTurn(it) }
        if (foldedTurns.isEmpty()) return null
        val summaryTurns = mutableListOf<ChatTurn>()
        // Carry the prior checkpoint forward so an incremental fold never drops older context.
        previous?.summary?.takeIf { it.isNotBlank() }?.let { prior ->
            summaryTurns += ChatTurn(
                role = Role.USER,
                text = "${COMPACTION_PREAMBLE}\n\n<compacted-summary>\n$prior\n</compacted-summary>"
            )
        }
        summaryTurns += foldedTurns

        val app = getApplication<Application>()
        _state.update { it.copy(agentStatus = app.getString(R.string.cmd_compact_running)) }
        val summary: String
        try {
            val (compactProvider, compactModel) = resolveAuxiliaryModel(
                settings.compactProviderId,
                settings.compactModelId,
                provider,
                model
            )
            val outcome = requestSummary(
                compactProvider,
                compactModel,
                systemPrompt,
                summaryTurns + ChatTurn(role = Role.USER, text = COMPACTION_INSTRUCTION)
            )
            summary = outcome.summary ?: run {
                toast(
                    app.getString(
                        R.string.cmd_compact_auto_failed,
                        outcome.error ?: app.getString(R.string.cmd_compact_blank)
                    )
                )
                return null
            }
        } finally {
            _state.update { it.copy(agentStatus = null) }
        }

        // The summary request can take minutes: never write the checkpoint into a conversation
        // the user switched to in the meantime.
        if (_state.value.conversation?.id != conversation.id) {
            _state.update { it.copy(agentStatus = null) }
            return null
        }
        val createdAt = System.currentTimeMillis()
        val throughId = prefix.last().id
        val pinnedMemory = if (settings.agentMemoryEnabled && !settings.incognito) {
            memoryStore.renderForPrompt().takeIf { it.isNotBlank() }
        } else null
        val tokensAfter = ContextBudget.estimateTokens(summary) + retained
        ContextIndex.append(app.filesDir, conversation.id, contextIndexEntries(newlyFolded))
        mutate { conv ->
            if (conv.id != conversation.id) conv else conv.copy(
                compaction = Compaction(
                    summary = summary,
                    throughMessageId = throughId,
                    covered = cut,
                    createdAt = createdAt,
                    tokensBefore = used,
                    tokensAfter = tokensAfter,
                    memorySnapshot = pinnedMemory
                )
            )
        }
        refreshCompactedMemorySnapshot(conversation.id, createdAt)
        persist(force = true)
        _state.update { it.copy(agentStatus = null) }
        toast(app.getString(R.string.cmd_compact_auto_done, newlyFolded.size))
        return summary
    }

    /** One index entry per folded message: id, role, and text + reasoning + search traces. */
    private fun contextIndexEntries(messages: List<ChatMessage>): List<Triple<String, String, String>> =
        messages.mapNotNull { m ->
            val searchPart = listOfNotNull(m.searchResults, m.searchTrace)
                .filter { it.isNotBlank() }
                .joinToString("\n")
            val text = listOfNotNull(
                m.text.takeIf { it.isNotBlank() },
                m.reasoning,
                searchPart.takeIf { it.isNotBlank() }
            ).joinToString("\n")
            if (text.isBlank()) null
            else Triple(m.id, m.role.name.lowercase(), text)
        }

    /**
     * Pins the current [MemoryStore.renderForPrompt] snapshot to a freshly created compaction
     * checkpoint. [buildTurns] then reuses this exact string for the checkpoint prefix so later
     * memory edits never rewrite the prompt prefix (KV-cache) of ordinary turns.
     */
    private fun refreshCompactedMemorySnapshot(conversationId: String, createdAt: Long) {
        val settings = _state.value.settings
        val snapshot = if (settings.agentMemoryEnabled && !settings.incognito) {
            memoryStore.renderForPrompt()
        } else ""
        if (snapshot.isBlank()) compactedMemorySnapshots.remove(conversationId)
        else compactedMemorySnapshots[conversationId] = createdAt to snapshot
    }

    // ------------------------------------------------------------ commands

    /**
     * True when [Conversation.compaction] should be applied to the model request: always when
     * auto-compact is on, and also for a manual `/compact` even when auto-compact is off.
     */
    private fun compactionActive(conversation: Conversation): Boolean {
        val compaction = conversation.compaction ?: return false
        if (_state.value.settings.autoCompact) return true
        return isManualCompaction(conversation.id, compaction.createdAt)
    }

    private fun commandPrefs() = getApplication<Application>()
        .getSharedPreferences(COMMAND_PREFS, android.content.Context.MODE_PRIVATE)

    /** Remembers that the latest compaction of [conversationId] was created manually. */
    private fun markManualCompaction(conversationId: String, createdAt: Long) {
        runCatching {
            val prefs = commandPrefs()
            val keys = prefs.getStringSet(KEY_MANUAL_COMPACTIONS, emptySet()).orEmpty().toMutableSet()
            keys.removeAll { it.startsWith("$conversationId:") }
            keys.add("$conversationId:$createdAt")
            prefs.edit().putStringSet(KEY_MANUAL_COMPACTIONS, keys).apply()
        }
    }

    private fun isManualCompaction(conversationId: String, createdAt: Long): Boolean {
        val keys = commandPrefs().getStringSet(KEY_MANUAL_COMPACTIONS, emptySet()).orEmpty()
        return "$conversationId:$createdAt" in keys
    }

    /** Effective system prompt of a conversation; respects the per-chat enable switch. */
    private fun effectiveSystemPrompt(conversation: Conversation, settings: AppSettings): String? {
        val baseWithProfile = if (conversation.systemPromptEnabled) {
            val base = conversation.systemPrompt.ifBlank { settings.defaultSystemPrompt }
                .takeIf { it.isNotBlank() }
            appendUserProfile(base, settings)
        } else null
        val withMemory = if (!settings.agentMemoryEnabled || settings.incognito) {
            baseWithProfile
        } else if (baseWithProfile.isNullOrBlank()) {
            AgentMemoryTool.POLICY_PROMPT
        } else {
            baseWithProfile + "\n\n" + AgentMemoryTool.POLICY_PROMPT
        }
        // DSH-style KV-cache-safe skill injection: keep the frozen session snapshot in the
        // static systemPrompt prefix; later skill changes are appended ephemerally to the
        // latest USER turn instead of mutating this prefix.
        val frozenSkillCatalog = conversation.skillCatalogSnapshot.orEmpty()
        return if (frozenSkillCatalog.isBlank()) withMemory
        else if (withMemory.isNullOrBlank()) SkillTool.USAGE_PROMPT + "\n\n" + frozenSkillCatalog
        else withMemory + "\n\n" + SkillTool.USAGE_PROMPT + "\n\n" + frozenSkillCatalog
    }

    /**
     * Appends the user's nickname / persona as a short, self-contained block. The original
     * system prompt is never rewritten; with an empty profile the input is returned untouched
     * so no blank lines leak into the request. A blank base yields the profile block alone.
     */
    private fun appendUserProfile(base: String?, settings: AppSettings): String? {
        val nickname = settings.userNickname.trim()
        val persona = settings.userPersona.trim()
        if (nickname.isEmpty() && persona.isEmpty()) return base
        val lines = buildList {
            if (nickname.isNotEmpty()) add("The user's nickname is $nickname. Address the user by this name when natural.")
            if (persona.isNotEmpty()) add("About the user (their background, preferences, or desired reply style):\n$persona")
        }
        val block = "User info:\n" + lines.joinToString("\n")
        return if (base.isNullOrBlank()) block else base + "\n\n" + block
    }

    /**
     * One transcript message as a plain wire turn for the summarizer, or null for messages that
     * carry nothing to summarize. The summary request sends NO tools, so tool calls are dropped
     * and tool results / attachments are flattened to text: a provider must never receive a
     * dangling tool protocol or an image a text-only fallback model cannot read.
     */
    private fun wireTurn(message: ChatMessage): ChatTurn? {
        if (message.role == Role.SYSTEM) return null
        if (message.role == Role.ASSISTANT && message.text.isBlank()) return null
        val notes = message.attachments.joinToString("\n") { a ->
            "[attachment: ${a.name}${a.mimeType.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}]"
        }
        if (message.role == Role.TOOL) {
            val body = listOf(message.text, notes).filter { it.isNotBlank() }.joinToString("\n")
            return ChatTurn(
                role = Role.USER,
                text = "[tool result: ${message.toolName ?: "tool"}]\n$body"
            )
        }
        val text = listOf(message.text, notes).filter { it.isNotBlank() }.joinToString("\n")
        if (text.isBlank()) return null
        return ChatTurn(role = message.role, text = text)
    }

    /** Human-readable model label: display alias when it differs from the wire id. */
    private fun modelLabel(model: ModelInfo): String =
        model.displayName.takeIf { it.isNotBlank() && it != model.id }?.let { "$it (${model.id})" } ?: model.id

    /**
     * A usable checkpoint must be Markdown with at least one of the section headings the
     * compaction instruction asks for; anything else is treated as a failed summary.
     */
    private fun isValidCompactionSummary(summary: String): Boolean {
        if (!summary.contains("## ")) return false
        // At least one Markdown heading line must carry one of the expected section names; allow
        // bold markers / numbering the model sometimes adds around the heading text.
        return summary.lineSequence()
            .filter { it.trimStart().startsWith("#") }
            .any { line ->
                val lower = line.lowercase()
                COMPACTION_SECTION_NAMES.any { lower.contains(it.lowercase()) }
            }
    }

    /**
     * Sends one compaction summary request: the given provider/model, the effective system
     * prompt, NO tools and effortId = null. Blank output, `StreamEvent.Failed`, thrown exceptions
     * and a timeout all come back as a real error string; cancellation is rethrown.
     */
    private suspend fun requestSummary(
        provider: ProviderConfig,
        model: ModelInfo,
        systemPrompt: String?,
        turns: List<ChatTurn>
    ): SummaryOutcome {
        val app = getApplication<Application>()
        val request = ChatRequest(
            provider = provider,
            model = model,
            systemPrompt = systemPrompt,
            turns = turns,
            effortId = null,
            tools = emptyList()
        )
        val out = StringBuilder()
        val completed: String? = try {
            withTimeoutOrNull(SUMMARY_TIMEOUT_MS) {
                ProviderRegistry.create(provider).stream(request).collect { event ->
                    when (event) {
                        is StreamEvent.Text -> out.append(event.delta)
                        is StreamEvent.Failed -> throw IllegalStateException(
                            event.message.ifBlank { "HTTP ${event.statusCode}" }
                        )
                        else -> Unit
                    }
                }
                "done"
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            return SummaryOutcome(
                error = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            )
        }
        if (completed == null) return SummaryOutcome(error = app.getString(R.string.cmd_compact_timeout))
        val summary = out.toString().trim()
        if (summary.isBlank()) return SummaryOutcome(error = app.getString(R.string.cmd_compact_blank))
        if (!isValidCompactionSummary(summary)) {
            return SummaryOutcome(error = app.getString(R.string.cmd_compact_invalid))
        }
        return SummaryOutcome(summary = summary)
    }

    /**
     * Finds DeepSeek V4.1 Flash for the `/compact` fallback: the DeepSeek provider (presetId
     * "deepseek" or baseUrl containing api.deepseek.com) with model id exactly "deepseek-flash".
     * A null target comes with a human-readable reason (missing provider, missing key, or the
     * primary request already was that same provider+model and must not be retried).
     */
    private fun resolveFlashFallback(
        state: AppUiState,
        primaryProvider: ProviderConfig,
        primaryModel: ModelInfo
    ): FallbackLookup {
        val app = getApplication<Application>()
        val candidates = state.settings.providers.filter { p ->
            p.presetId == "deepseek" || p.baseUrl.contains("api.deepseek.com", ignoreCase = true)
        }
        if (candidates.isEmpty()) {
            return FallbackLookup(reason = app.getString(R.string.cmd_compact_fallback_missing_provider))
        }
        val provider = candidates.firstOrNull { it.apiKey.isNotBlank() }
            ?: return FallbackLookup(reason = app.getString(R.string.cmd_compact_fallback_no_key, candidates.first().name))
        val model = state.modelsByProvider[provider.id]?.firstOrNull { it.id == FLASH_MODEL_ID }
            ?: CapabilityResolver.resolve(provider, RemoteModelMeta(id = FLASH_MODEL_ID))
        if (primaryProvider.id == provider.id && primaryModel.id == FLASH_MODEL_ID) {
            return FallbackLookup(reason = app.getString(R.string.cmd_compact_fallback_same, FLASH_MODEL_ID))
        }
        return FallbackLookup(target = provider to model)
    }

    /**
     * Stores the new compaction on the conversation it was computed for, provided that
     * conversation is still open. The transcript messages are left untouched.
     */
    private fun commitCompaction(
        conversationId: String,
        summary: String,
        throughMessageId: String,
        covered: Int,
        tokensBefore: Int,
        contextLimit: Int,
        systemPrompt: String?
    ): Boolean {
        val app = getApplication<Application>()
        val now = System.currentTimeMillis()
        if (_state.value.conversation?.id != conversationId) {
            toast(app.getString(R.string.cmd_compact_switched))
            return false
        }
        markManualCompaction(conversationId, now)
        _state.update { st ->
            val conv = st.conversation
            if (conv == null || conv.id != conversationId) st else st.copy(
                conversation = conv.copy(
                    compaction = Compaction(
                        summary = summary,
                        throughMessageId = throughMessageId,
                        covered = covered,
                        createdAt = now,
                        tokensBefore = tokensBefore
                    )
                ),
                contextUsed = ContextBudget.estimateTokens(summary) +
                    ContextBudget.estimateTokens(systemPrompt.orEmpty()) +
                    conv.messages.drop(covered).sumOf { ContextBudget.messageTokens(it) },
                contextLimit = contextLimit
            )
        }
        refreshCompactedMemorySnapshot(conversationId, now)
        persist(force = true)
        return true
    }

    /**
     * Manual `/compact`: folds every message before the latest visible user turn into the
     * conversation's compaction summary, regardless of the auto-compact threshold or toggle.
     * An existing summary is merged with only the messages not folded yet; the latest user turn
     * and everything after it stay verbatim in the transcript and in the model context.
     */
    private suspend fun runCompactCommand() {
        val app = getApplication<Application>()
        val st = _state.value
        val conv = st.conversation
        if (conv == null) {
            toast(app.getString(R.string.cmd_compact_nothing))
            return
        }
        _state.update { it.copy(agentStatus = app.getString(R.string.cmd_compact_running)) }

        val provider = st.settings.providers.firstOrNull { it.id == conv.providerId }
        if (provider == null) {
            toast(app.getString(R.string.cmd_compact_no_provider))
            return
        }
        val pinned = st.settings.pinnedModels[conv.providerId]
        val model = st.modelsByProvider[conv.providerId]?.firstOrNull { it.id == conv.modelId }
            ?: st.modelsByProvider[conv.providerId]?.firstOrNull { pinned != null && it.id == pinned }
        if (model == null) {
            toast(app.getString(R.string.cmd_compact_no_model))
            return
        }

        // Keep the latest visible user turn and everything after it; fold only what comes before.
        val messages = conv.messages
        val cut = messages.indexOfLast { it.role == Role.USER && !it.internal }
        if (cut <= 0) {
            toast(app.getString(R.string.cmd_compact_nothing))
            return
        }
        // A blank/absent prior summary is ignored; a real one is merged with the not-yet-folded span.
        val previous = conv.compaction?.takeIf { it.summary.isNotBlank() }
        val previousEnd = if (previous != null) {
            messages.indexOfFirst { it.id == previous.throughMessageId }
        } else -1
        if (previous != null && previousEnd >= cut - 1) {
            toast(app.getString(R.string.cmd_compact_nothing))
            return
        }
        val newFrom = if (previous != null) (previousEnd + 1).coerceAtLeast(0) else 0
        val foldedSlice = messages.subList(newFrom, cut)
        val newlyFolded = foldedSlice.filter { !it.internal }
        if (newlyFolded.isEmpty()) {
            toast(app.getString(R.string.cmd_compact_nothing))
            return
        }

        val settings = st.settings
        val systemPrompt = effectiveSystemPrompt(conv, settings)
        val turns = mutableListOf<ChatTurn>()
        if (previous != null) {
            // The summarizer must see the prior checkpoint, not only raw messages already folded.
            turns += ChatTurn(
                role = Role.USER,
                text = "${COMPACTION_PREAMBLE}\n\n<compacted-summary>\n${previous.summary}\n</compacted-summary>"
            )
        }
        messages.subList(newFrom, cut).forEach { m -> wireTurn(m)?.let { turns += it } }
        turns += ChatTurn(role = Role.USER, text = COMPACTION_INSTRUCTION)

        val budget = ContextBudget.effectiveBudget(model.contextWindow)
        val tokensBefore = ContextBudget.conversationTokens(conv, systemPrompt)
        val throughId = messages[cut - 1].id
        val foldedCount = newlyFolded.size

        // Primary: the conversation's current provider + model.
        val primary = requestSummary(provider, model, systemPrompt, turns)
        val primarySummary = primary.summary
        if (primarySummary != null) {
            // Index only after a summary actually succeeded: a failed attempt that is retried must
            // not append the same folded messages to the jsonl again.
            ContextIndex.append(app.filesDir, conv.id, contextIndexEntries(foldedSlice))
            if (commitCompaction(conv.id, primarySummary, throughId, cut, tokensBefore, budget, systemPrompt)) {
                toast(app.getString(R.string.cmd_compact_done, modelLabel(model), foldedCount))
            }
            return
        }
        val primaryError = primary.error ?: app.getString(R.string.cmd_compact_blank)

        // Fallback: DeepSeek V4.1 Flash ("deepseek-flash" on the DeepSeek provider).
        val fallback = resolveFlashFallback(st, provider, model)
        val target = fallback.target
        if (target == null) {
            toast(app.getString(R.string.cmd_compact_failed, primaryError, fallback.reason))
            return
        }
        val (fallbackProvider, fallbackModel) = target
        val second = requestSummary(fallbackProvider, fallbackModel, systemPrompt, turns)
        val secondSummary = second.summary
        if (secondSummary != null) {
            ContextIndex.append(app.filesDir, conv.id, contextIndexEntries(foldedSlice))
            if (commitCompaction(conv.id, secondSummary, throughId, cut, tokensBefore, budget, systemPrompt)) {
                toast(app.getString(R.string.cmd_compact_done_fallback, modelLabel(fallbackModel), foldedCount))
            }
            return
        }
        val secondError = second.error ?: app.getString(R.string.cmd_compact_blank)
        toast(app.getString(R.string.cmd_compact_failed, primaryError, secondError))
    }

    /**
     * `/reset`: clears the local llama.cpp server's KV/prompt cache through its HTTP API.
     * Cloud and remote providers are rejected without any network call; no process is restarted.
     */
    private suspend fun runResetCommand() {
        val app = getApplication<Application>()
        val st = _state.value
        val conv = st.conversation
        val provider = conv?.let { c -> st.settings.providers.firstOrNull { it.id == c.providerId } }
        if (provider == null || !LocalModelControl.isLocalProvider(provider.baseUrl)) {
            toast(app.getString(R.string.cmd_reset_not_local))
            return
        }
        _state.update { it.copy(agentStatus = app.getString(R.string.cmd_reset_running)) }
        when (val result = LocalModelControl.eraseKvCache(provider.baseUrl)) {
            is KvEraseResult.Success -> {
                val slots = result.slots.joinToString(", ")
                toast(
                    if (result.fallback) app.getString(R.string.cmd_reset_done_fallback)
                    else app.getString(R.string.cmd_reset_done, slots)
                )
            }
            is KvEraseResult.Failure -> toast(app.getString(R.string.cmd_reset_failed, result.message))
        }
    }

    private fun stream(
        conversation: Conversation,
        provider: ProviderConfig,
        model: ModelInfo,
        assistantId: String,
        historyLimit: Int? = null
    ) {
        val st = _state.value
        val settings = st.settings
        var currentId = assistantId
        // A previous turn's tool_media files (crash/cancel leftovers) must not leak into this
        // turn's attachment list. Clear before the new loop starts; live files are recreated
        // on demand by read_image/read_video/read_audio and removed again in finally below.
        runCatching { File(getApplication<Application>().filesDir, TOOL_MEDIA_DIR).deleteRecursively() }
        lastAutoSpokenId = null
        _state.update { it.copy(generating = true, streamingMessageId = currentId) }
        liveReply.value = LiveReply(messageId = currentId)

        val systemPrompt = effectiveSystemPrompt(conversation, settings)
        val effort = conversation.effortId?.takeIf { it == Efforts.NONE || model.efforts.contains(it) }

        var turns = buildTurns(conversation, currentId, historyLimit)

        // Search state is expressed by whether web_search is present in `tools`. Never inject a
        // per-toggle sentence into the system prompt: toggling search would otherwise rewrite the
        // very first message and invalidate the provider's prefix/KV cache.
        var effectivePrompt = systemPrompt

        val lang = settings.language.ifBlank { java.util.Locale.getDefault().language }
        val zh = lang.startsWith("zh")
        val datePattern = "yyyy-MM-dd"
        val now = java.util.Date()
        val dateText = java.text.SimpleDateFormat(datePattern, java.util.Locale.ROOT).format(now)
        val modelName = model.displayName.ifBlank { model.id }
        val modelIdText = model.id
        val providerName = provider.name.ifBlank { provider.id }
        val userText = settings.userNickname.trim()
        // Persona cards can reference whatever is actually answering right now. Chinese IMEs
        // happily produce full-width braces, so normalise those before matching. One single-pass
        // scan keeps a replacement value (e.g. a nickname containing "{{") from being re-expanded,
        // and a lambda replacement keeps `$` / `\` in a name from throwing.
        fun fill(text: String?): String? {
            if (text == null) return null
            val normalized = text.replace('\uFF5B', '{').replace('\uFF5D', '}')
            if (!normalized.contains("{{")) return normalized
            return SYSTEM_PROMPT_VAR_REGEX.replace(normalized) { m ->
                when (m.groupValues[1].lowercase()) {
                    "model" -> modelName
                    "model_id" -> modelIdText
                    "provider" -> providerName
                    "user" -> userText
                    "date" -> dateText
                    else -> m.value
                }
            }
        }
        effectivePrompt = fill(effectivePrompt)
        // SillyTavern World Info / Lorebook injection (KV-cache friendly):
        // constant entries stay in the static systemPrompt prefix; keyword-triggered entries
        // append ephemerally to the latest USER turn so earlier history prefix stays stable.
        val boundBookId = conversation.worldBookId
        if (settings.rpEnabled && !settings.rpUninstalled && !boundBookId.isNullOrBlank()) {
            val book = st.rpWorldBooks.firstOrNull { it.id == boundBookId }
            if (book != null) {
                val recentTexts = turns.takeLast(book.scanDepth.coerceAtLeast(1) * 2).map { it.text }
                val lore = WorldInfoEngine.evaluate(listOf(book), recentTexts, book.tokenBudget)
                if (lore.constantText.isNotBlank()) {
                    effectivePrompt = listOfNotNull(effectivePrompt?.takeIf { it.isNotBlank() }, lore.constantText)
                        .joinToString("\n\n")
                }
                if (lore.dynamicText.isNotBlank()) {
                    val lastUserIdx = turns.indexOfLast { it.role == Role.USER }
                    if (lastUserIdx >= 0) {
                        val target = turns[lastUserIdx]
                        val wrappedLore = "<world-info>\n[以下为必须遵循的世界书设定，请自然融入当前剧情与角色言行中]\n${lore.dynamicText}\n</world-info>"
                        turns = turns.toMutableList().also {
                            it[lastUserIdx] = target.copy(text = target.text + "\n\n" + wrappedLore)
                        }
                        if (settings.rpWorldbookToastEnabled) {
                            toast("已触发世界书 ${lore.matchedCount} 条")
                        }
                    }
                }
                android.util.Log.d("AtomindRP", "lore book=${book.name} matched=${lore.matchedCount} constLen=${lore.constantText.length} dynLen=${lore.dynamicText.length}")
            }
        }
        // DSH-style incremental skill catalog update: pin the snapshot on first turn,
        // and if skills change mid-session, append only a tail <system-reminder> block
        // to the latest USER turn so the earlier KV-cache prefix stays intact.
        val liveSkillCatalog = if (settings.moduleSkillsEnabled) SkillTool.catalogPrompt(skillStore.list()) else ""
        val pinnedSkillCatalog = conversation.skillCatalogSnapshot
        if (pinnedSkillCatalog == null && liveSkillCatalog.isNotBlank()) {
            val updatedConv = conversation.copy(skillCatalogSnapshot = liveSkillCatalog)
            if (!settings.incognito) conversationStore.save(updatedConv)
            _state.update { if (it.conversation?.id == updatedConv.id) it.copy(conversation = updatedConv) else it }
            val lastUserIdx = turns.indexOfLast { it.role == Role.USER }
            if (lastUserIdx >= 0) {
                val target = turns[lastUserIdx]
                val block = "\n\n<system-reminder>\n${SkillTool.USAGE_PROMPT}\n\n$liveSkillCatalog\n</system-reminder>"
                turns = turns.toMutableList().also { it[lastUserIdx] = target.copy(text = target.text + block) }
            }
        } else if (pinnedSkillCatalog != null && liveSkillCatalog != pinnedSkillCatalog) {
            val lastUserIdx = turns.indexOfLast { it.role == Role.USER }
            if (lastUserIdx >= 0) {
                val target = turns[lastUserIdx]
                val block = if (!settings.moduleSkillsEnabled) {
                    "\n\n<system-reminder>\nThe Skills module is now disabled. Ignore every earlier <available_skills> list in this session and do not call the `skill` tool until re-enabled.\n</system-reminder>"
                } else if (liveSkillCatalog.isBlank()) {
                    "\n\n<system-reminder>\nThe available skill catalog changed and is now empty. Ignore every earlier <available_skills> list in this session.\n</system-reminder>"
                } else {
                    "\n\n<system-reminder>\nThe available skill catalog changed. This complete catalog replaces every earlier available-skills list in this session:\n\n$liveSkillCatalog\n</system-reminder>"
                }
                turns = turns.toMutableList().also { it[lastUserIdx] = target.copy(text = target.text + block) }
            }
        }
        // KV-cache friendly time injection: attach wall-clock time to the latest USER turn
        // only (ephemerally in the outgoing request), never mutating the system prompt prefix.
        if (settings.sendCurrentTime) {
            val tz = java.util.TimeZone.getDefault()
            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(now)
            val offset = java.text.SimpleDateFormat("XXX", java.util.Locale.ROOT).format(now)
            val timeTag = if (zh) {
                "\n\n<current-time>$stamp $offset (${tz.id})</current-time>"
            } else {
                "\n\n<current-time>$stamp $offset (${tz.id})</current-time>"
            }
            val lastUserIdx = turns.indexOfLast { it.role == Role.USER }
            if (lastUserIdx >= 0) {
                val target = turns[lastUserIdx]
                turns = turns.toMutableList().also {
                    it[lastUserIdx] = target.copy(text = target.text + timeTag)
                }
            }
        }

        val systemImages = if (conversation.systemPromptEnabled) {
            conversation.systemImages.filter { com.atomind.chat.data.model.MediaTypes.isImage(it.resolvedMime()) }
        } else emptyList()
        val nativeSystemImages = provider.protocol == com.atomind.chat.data.model.Protocol.OPENAI_CHAT
        val requestTurns = if (!nativeSystemImages && systemImages.isNotEmpty()) {
            listOf(
                ChatTurn(
                    role = Role.USER,
                    text = "以下是系统提示词附带的固定图片，请在整段对话中持续遵循相关要求。",
                    attachments = systemImages
                )
            ) + turns
        } else {
            turns
        }
        val request = ChatRequest(
            provider = provider,
            model = model,
            systemPrompt = effectivePrompt,
            systemImages = if (nativeSystemImages) systemImages else emptyList(),
            turns = requestTurns,
            effortId = effort,
            webSearch = false
        )

        val searchRoute = settings.searchRoute.ifBlank { "bing_free" }
        val searchTarget = if (conversation.webSearch) DeepSeekSearch.target(settings) else null
        // Pin the search engine schema at conversation start so switching engines mid-session
        // NEVER mutates the leading tools[] prefix (100% KV-cache safe). On engine switch, we
        // append a tail <system-reminder> announcing the new engine capabilities instead.
        val pinnedSearchRoute = conversation.searchRouteSnapshot ?: searchRoute.also {
            val updatedConv = conversation.copy(searchRouteSnapshot = it)
            if (!settings.incognito) conversationStore.save(updatedConv)
            _state.update { s -> if (s.conversation?.id == updatedConv.id) s.copy(conversation = updatedConv) else s }
        }
        if (conversation.searchRouteSnapshot != null && conversation.searchRouteSnapshot != searchRoute) {
            val lastUserIdx = turns.indexOfLast { it.role == Role.USER }
            if (lastUserIdx >= 0) {
                val target = turns[lastUserIdx]
                val note = "\n\n<system-reminder>\n搜索引擎已切换：${DeepSeekSearch.routeCapabilitySummary(searchRoute)}\n调用 web_search 时请严格遵守当前搜索引擎的能力与参数；若当前引擎不支持图片搜索，请不要传 type=text_to_image 或 image_to_image。\n</system-reminder>"
                turns = turns.toMutableList().also { it[lastUserIdx] = target.copy(text = target.text + note) }
            }
        }
        // bing_free needs no credential; deepseek needs a resolved key (dedicated or LLM fallback).
        val searchReady = conversation.webSearch &&
            (searchRoute == "bing_free" || searchRoute == "searxng" || searchRoute == "custom" || (searchRoute == "deepseek" && searchTarget != null) || settings.searchApiKey.isNotBlank())
        val hasContextIndex = ContextIndex.hasIndex(getApplication<Application>().filesDir, conversation.id)
        val memoryEnabled = settings.moduleMemoryEnabled && settings.agentMemoryEnabled && !settings.incognito
        val isRpConversation = !conversation.rpCardId.isNullOrBlank()
        // DSH-style incremental tool/module state update: freeze the baseline snapshot on
        // first turn and, when any module/tool toggle changes mid-session, append only a
        // structured <system-reminder> block to the latest USER turn so the KV-cache prefix
        // and leading tools[] stay 100% stable.
        val sandboxActive = settings.sandboxEnabled && !settings.sandboxDeleted && !isRpConversation
        val currentToolStateSummary = buildString {
            appendLine("- web_search: ${if (conversation.webSearch) "enabled" else "disabled"} | route=${searchRoute} (${DeepSeekSearch.routeCapabilitySummary(searchRoute)})")
            appendLine("- linux_sandbox: ${when {
                isRpConversation -> "disabled (RP session)"
                settings.sandboxDeleted -> "uninstalled (rootfs deleted)"
                settings.sandboxEnabled -> "enabled"
                else -> "disabled"
            }}")
            appendLine("- shell_permission_mode: ${settings.shellPermissionMode}")
            appendLine("- shizuku_shell: ${if (settings.shizukuShellEnabled && !isRpConversation) "enabled" else "disabled"}")
            appendLine("- skills_module: ${if (settings.moduleSkillsEnabled) "enabled" else "disabled"}")
            append("- memory_module: ${if (memoryEnabled) "enabled" else "disabled"}")
        }
        val pinnedToolState = conversation.toolStateSnapshot
        if (pinnedToolState == null) {
            val updatedConv = (_state.value.conversation ?: conversation).copy(toolStateSnapshot = currentToolStateSummary)
            if (!settings.incognito) conversationStore.save(updatedConv)
            _state.update { s -> if (s.conversation?.id == updatedConv.id) s.copy(conversation = updatedConv) else s }
        } else if (pinnedToolState != currentToolStateSummary) {
            val updatedConv = (_state.value.conversation ?: conversation).copy(toolStateSnapshot = currentToolStateSummary)
            if (!settings.incognito) conversationStore.save(updatedConv)
            _state.update { s -> if (s.conversation?.id == updatedConv.id) s.copy(conversation = updatedConv) else s }
            val lastUserIdx = turns.indexOfLast { it.role == Role.USER }
            if (lastUserIdx >= 0) {
                val target = turns[lastUserIdx]
                val reminder = "\n\n<system-reminder>\n工具状态已更新（此列表为当前完整状态，请以最新状态为准调用工具）：\n$currentToolStateSummary\n</system-reminder>"
                turns = turns.toMutableList().also { it[lastUserIdx] = target.copy(text = target.text + reminder) }
            }
        }
        val toolStateRequest = request.copy(turns = if (!nativeSystemImages && systemImages.isNotEmpty()) requestTurns.take(1) + turns else turns)
        val toolSpecs = buildList {
            // Keep core tool definitions in a fixed order across turns so toggling web_search
            // or triggering compaction never mutates the leading KV-cache prefix.
            add(DeepSeekSearch.specForRoute(pinnedSearchRoute))
            add(CONTEXT_SEARCH_SPEC)
            add(SEARCH_HISTORY_SPEC)
            // Local Linux sandbox is enabled by default; its availability is signalled by
            // presence in the tools array, not by prose in the system prompt.
            if (!isRpConversation) {
                add(BASH_SPEC)
                // Deliver any sandbox file (Excel/Word/PDF/image/audio/video/archive/code) to the user
                // as a DSH-style card and a copy in the phone's Download folder.
                add(FileSubmission.TOOL_SPEC)
                // Multimodal sandbox readers: always advertised to keep the tool block prefix stable
                // for KV-cache reuse; read_video converts clips to image frames so any vision model
                // understands them without vendor-specific video parts.
                addAll(MediaReadTool.ALL_SPECS)
            }
            if (memoryEnabled) add(AgentMemoryTool.TOOL_SPEC)
            // Keep SkillTool.SPEC always present in tools to preserve KV-cache prefix stability.
            add(SkillTool.SPEC)
            if (!isRpConversation && _state.value.settings.shizukuShellEnabled) add(ShizukuShell.SPEC)
            if (_state.value.settings.ttsRoute == "qwen" &&
                _state.value.settings.qwenTtsEmotion == "auto"
            ) add(VOICE_EMO_SPEC)
        }
        var baseRequest = toolStateRequest.copy(tools = toolSpecs)
        val oriQuestion = turns.lastOrNull { it.role == Role.USER }?.text?.take(128)

        genJob = viewModelScope.launch {
            var reasoningBuffer = StringBuilder()
            var reasoningLastStep = false
            var textBuffer = StringBuilder()
            val searchLog = StringBuilder()
            val speechBuffer = StringBuilder()
            var speechStarted = false
            var citations: String? = null
            var pendingTurns = listOf<ChatTurn>()
            var lastFlush = 0L
            var finishWarning: String? = null
            tts.stop()

            // Fold the oldest exchanges before this request if we are near the window limit.
            runCatching {
                maybeCompact(conversation, provider, model, effectivePrompt, turns)
            }.getOrNull()?.let {
                turns = buildTurns(_state.value.conversation ?: conversation, currentId, historyLimit)
                // The fold just wrote an index: expose context_search in THIS same request so
                // the model can pull early details back immediately.
                if (baseRequest.tools.none { it.name == CONTEXT_SEARCH_SPEC.name } &&
                    ContextIndex.hasIndex(getApplication<Application>().filesDir, conversation.id)
                ) {
                    baseRequest = baseRequest.copy(tools = baseRequest.tools + CONTEXT_SEARCH_SPEC)
                }
            }

            // Pushing every token straight into the state forces the whole transcript to
            // recompose ~50x/s, which shows up as dropped frames on long answers. Coalesce the
            // live text/reasoning at ~30fps; Finished and round boundaries always flush.
            fun flushLive(force: Boolean = false) {
                val now = android.os.SystemClock.uptimeMillis()
                if (!force && now - lastFlush < 50L) return
                lastFlush = now
                liveReply.value = LiveReply(
                    messageId = currentId,
                    text = textBuffer.toString(),
                    reasoning = reasoningBuffer.toString()
                )
            }

            fun appendStep(line: String) {
                if (reasoningBuffer.trimEnd().endsWith(line.trim())) return
                if (reasoningBuffer.isNotEmpty()) reasoningBuffer.append('\n')
                reasoningBuffer.append(REASONING_STEP_MARK).append(line)
                reasoningLastStep = true
                liveReply.value = LiveReply(
                    messageId = currentId,
                    text = textBuffer.toString(),
                    reasoning = reasoningBuffer.toString()
                )
            }

            // DSH-style tool rows: "<title> · <summary>", e.g. "运行命令 · 列出当前目录文件".
            // While a tool is running the same text is shown in the live status line; when it
            // settles, one row is appended to the process log with its outcome.
            val toolApp = getApplication<Application>()
            fun toolLabel(titleRes: Int, summary: String): String {
                val title = toolApp.getString(titleRes)
                val s = summary.trim().replace('\n', ' ').take(80)
                return if (s.isBlank()) title else "$title · $s"
            }
            fun setAgentStatus(status: String?) {
                _state.update { it.copy(agentStatus = status) }
            }

            suspend fun runRound(req: ChatRequest): List<JSONObject> {
                val calls = mutableListOf<JSONObject>()
                finishWarning = null
                ProviderRegistry.create(provider).stream(req).collect { event ->
                    when (event) {
                        is StreamEvent.Text -> {
                            textBuffer.append(event.delta)
                            flushLive()
                            persist()
                        }

                        is StreamEvent.ToolCalls -> runCatching {
                            val arr = JSONArray(event.calls)
                            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { calls.add(it) }
                        }

                        is StreamEvent.Reasoning -> {
                            if (reasoningLastStep && reasoningBuffer.isNotEmpty()) reasoningBuffer.append('\n')
                            reasoningBuffer.append(event.delta)
                            reasoningLastStep = false
                            flushLive()
                        }

                        is StreamEvent.ToolStatus -> {
                            val raw = event.text
                            val line = when {
                                raw.startsWith("search:") -> {
                                    val q = raw.removePrefix("search:").trim()
                                    if (q.isEmpty()) "\ud83c\udf10 搜索" else "\ud83c\udf10 搜索：$q"
                                }
                                raw == "page:" -> "\ud83c\udf10 阅读网页"
                                raw == "find:" -> "\ud83c\udf10 网页内查找"
                                else -> null
                            }
                            if (line != null) {
                                searchLog.append(line).append('\n')
                                appendStep(line)
                                _state.update { it.copy(searchStatus = line.removePrefix("\ud83c\udf10 ")) }
                            } else if (raw.isBlank()) {
                                _state.update { it.copy(searchStatus = null) }
                            }
                        }

                        is StreamEvent.SearchArtifacts -> {
                            val count = runCatching { JSONArray(event.citations ?: "").length() }
                                .getOrDefault(0)
                            if (count > 0) {
                                val line = "\ud83c\udf10 搜索到 $count 个网页"
                                appendStep(line)
                                searchLog.append(line).append('\n')
                            }
                            citations = event.citations ?: citations
                            updateMessage(currentId) {
                                it.copy(
                                    reasoning = reasoningBuffer.toString(),
                                    serverToolCalls = event.serverToolCalls ?: it.serverToolCalls,
                                    citations = citations ?: it.citations
                                )
                            }
                        }

                        is StreamEvent.TokenUsage -> updateMessage(currentId) { it.copy(usage = event.usage) }

                        is StreamEvent.Finished -> {
                            flushLive(force = true)
                            finishWarning = finishWarningFor(event.reason)
                        }

                        is StreamEvent.Failed -> {
                            updateMessage(currentId) { it.copy(error = event.message) }
                            _state.update { it.copy(searchStatus = null, agentStatus = null) }
                            throw StreamFailure(event.message)
                        }
                    }
                }
                return calls
            }

            /** Runs one streaming round, retrying transient network aborts instead of dying. */
            suspend fun runRoundWithRetry(req: ChatRequest): List<JSONObject> {
                val maxRetries = if (provider.retryStrategy == "none") 0 else 5
                var attempt = 0
                var current = req
                while (true) {
                    try {
                        return runRound(current)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        if (!isTransientNetworkError(error) || attempt >= maxRetries) throw error
                        attempt++
                        appendStep("\u26a0\ufe0f 连接中断，正在重试（$attempt/$maxRetries）")
                        _state.update { it.copy(searchStatus = "连接中断，正在重试…") }
                        delay(700L * attempt)
                        // If part of the answer already reached the screen, hand it back to the
                        // model so it continues from there instead of repeating the whole reply.
                        val partial = textBuffer.toString()
                        if (partial.isNotBlank()) {
                            current = current.copy(
                                turns = current.turns + listOf(
                                    ChatTurn(role = Role.ASSISTANT, text = partial),
                                    ChatTurn(
                                        role = Role.USER,
                                        text = "（网络中断前的回答已经显示给用户，见上一条，请从中断处继续，不要重复）"
                                    )
                                )
                            )
                        }
                    }
                }
            }

            try {
                var round = 0
                while (true) {
                    // From here until the next tool starts, the visible loader means "still
                    // generating" (which includes a model silently streaming tool-call arguments).
                    _state.update { it.copy(agentStatus = null) }
                    val calls = runRoundWithRetry(baseRequest.copy(turns = turns + pendingTurns))
                    // No round cap: the model decides how many searches it needs. The loop only
                    // ends when the model stops asking for tools.
                    if (calls.isEmpty()) break
                    val hasCtx = ContextIndex.hasIndex(getApplication<Application>().filesDir, conversation.id)
                    val hasHistory = hasSearchHistory(conversation)
                    round++
                    val assistantTurn = ChatTurn(
                        role = Role.ASSISTANT,
                        text = "",
                        toolCalls = JSONArray(calls.map { call ->
                            val copy = JSONObject(call.toString())
                            val fn = copy.optJSONObject("function")
                            if (fn != null) {
                                val rawArgs = fn.optString("arguments", "").trim()
                                val validArgs = if (rawArgs.isEmpty() || runCatching { JSONObject(rawArgs) }.isFailure) "{}" else rawArgs
                                fn.put("arguments", validArgs)
                            }
                            copy
                        }).toString()
                    )
                    val toolTurns = mutableListOf<ChatTurn>()
                    // Internal media attachments produced by read_image/read_video/read_audio this
                    // round. They ride on an extra internal user turn appended after the tool
                    // results, because OpenAI/Anthropic/Gemini all reject media on role=tool.
                    val mediaAttachments = mutableListOf<Attachment>()
                    val mediaSources = mutableListOf<String>()
                    for ((index, call) in calls.withIndex()) {
                        val callId = call.optString("id").ifBlank { "call_${round}_$index" }
                        val fn = call.optJSONObject("function")
                        val name = fn?.optString("name").orEmpty()
                        val args = runCatching {
                            JSONObject(fn?.optString("arguments").orEmpty().ifBlank { "{}" })
                        }.getOrDefault(JSONObject())
                        // Sandbox-backed tools stay in the tools array (KV-cache stable); when the
                        // sandbox is disabled or its rootfs deleted they answer with a tool message.
                        val sandboxOff = name == BASH_SPEC.name ||
                            name == FileSubmission.TOOL_NAME ||
                            name == MediaReadTool.TOOL_READ_IMAGE ||
                            name == MediaReadTool.TOOL_READ_VIDEO ||
                            name == MediaReadTool.TOOL_READ_AUDIO
                        if (sandboxOff) {
                            val live = _state.value.settings
                            // Disabled or deleted always short-circuits with a tool message so the
                            // tools array (and its KV-cache prefix) stays unchanged. A missing
                            // rootfs is handled by LinuxSandbox.run() for bash; submit/read_*
                            // keep working on /workspace files that still exist on disk.
                            if (isRpConversation) {
                                toolTurns += ChatTurn(
                                    role = Role.TOOL,
                                    text = "当前为角色扮演（酒馆）对话，Linux 沙盒与 Shell 工具已禁用。",
                                    toolCallId = callId,
                                    toolName = name
                                )
                                appendStep(toolLabel(R.string.sandbox_tool_step_title, name))
                                continue
                            }
                            if (!live.sandboxEnabled || live.sandboxDeleted || (name == BASH_SPEC.name && live.shellPermissionMode == "off")) {
                                val app = getApplication<Application>()
                                val reason = when {
                                    !live.sandboxEnabled -> app.getString(R.string.sandbox_tool_disabled)
                                    name == BASH_SPEC.name && live.shellPermissionMode == "off" -> "Shell 命令权限当前为「禁止」，用户可在 设置 → Linux 沙盒 中调整为「自动」或「完全」。"
                                    else -> app.getString(R.string.sandbox_tool_deleted)
                                }
                                toolTurns += ChatTurn(
                                    role = Role.TOOL,
                                    text = reason,
                                    toolCallId = callId,
                                    toolName = name
                                )
                                appendStep(toolLabel(R.string.sandbox_tool_step_title, name))
                                continue
                            }
                        }
                        // A disabled tool must still receive a tool message. Breaking out here
                        // dropped the call and produced an empty answer with no error.
                        if (name == BASH_SPEC.name) {
                            val command = args.optString("command").trim()
                            if (command.isBlank()) {
                                toolTurns += ChatTurn(Role.TOOL, "命令为空。", toolCallId = callId, toolName = name)
                            } else {
                                val liveShellMode = _state.value.settings.shellPermissionMode
                                if (liveShellMode == "auto") {
                                    val approval = reviewShellCommandRisk(command, provider, model)
                                    if (!approval.first) {
                                        appendStep(toolLabel(R.string.tool_title_bash, "已拦截 · ${approval.second}"))
                                        toolTurns += ChatTurn(
                                            Role.TOOL,
                                            "[Shell 自动审批已拒绝] 风险原因：${approval.second}",
                                            toolCallId = callId,
                                            toolName = name
                                        )
                                        continue
                                    }
                                }
                                val app = getApplication<Application>()
                                // DSH's bash summary: the model's short description first, then
                                // the command itself (first line) when no description was given.
                                val summary = args.optString("description").trim().ifBlank {
                                    command.lineSequence().firstOrNull().orEmpty().trim()
                                }
                                // Python commands are labelled as code execution, matching DSH's
                                // separate "run code" row, while keeping the same "title · summary"
                                // shape and the model's description as the summary.
                                val firstToken = command.lineSequence().firstOrNull().orEmpty()
                                    .trim().substringBefore(' ').substringAfterLast('/')
                                val isPython = firstToken.startsWith("python") ||
                                    command.lineSequence().any { it.trimStart().startsWith("python3 ") || it.trimStart().startsWith("python ") }
                                val titleRes = if (isPython) R.string.tool_title_python else R.string.tool_title_bash
                                val label = toolLabel(titleRes, summary)
                                setAgentStatus(label)
                                _state.update { it.copy(searchStatus = null) }
                                val commandResult = try {
                                    LinuxSandbox.run(
                                        context = app,
                                        command = command,
                                        conversationId = conversation.id,
                                        conversationCreatedAt = conversation.createdAt
                                    )
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (error: Exception) {
                                    LinuxSandbox.Result(1, error.message ?: error.javaClass.simpleName, false)
                                } finally {
                                    setAgentStatus(null)
                                }
                                val outcome = when {
                                    commandResult.timedOut -> app.getString(R.string.tool_step_timed_out)
                                    commandResult.exitCode == 0 -> app.getString(R.string.tool_step_done)
                                    else -> app.getString(R.string.tool_step_exit_code, commandResult.exitCode)
                                }
                                appendStep("$label · $outcome")
                                toolTurns += ChatTurn(
                                    role = Role.TOOL,
                                    text = commandResult.asToolText(),
                                    toolCallId = callId,
                                    toolName = name
                                )
                            }
                            continue
                        }
                        if (name == FileSubmission.TOOL_NAME) {
                            val app = getApplication<Application>()
                            val path = args.optString("path").trim()
                            if (path.isBlank()) {
                                toolTurns += ChatTurn(Role.TOOL, "路径为空。", toolCallId = callId, toolName = name)
                            } else {
                                val label = toolLabel(R.string.tool_title_submit, path.substringAfterLast('/'))
                                setAgentStatus(label)
                                _state.update { it.copy(searchStatus = null) }
                                val res = try {
                                    FileSubmission.submit(
                                        app,
                                        path,
                                        args.optString("description").takeIf { it.isNotBlank() },
                                        conversationId = conversation.id
                                    )
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (e: Exception) {
                                    com.atomind.chat.data.files.SubmissionResult(
                                        null, null, e.message ?: e.javaClass.simpleName,
                                        "无法提交：${e.message ?: e.javaClass.simpleName}"
                                    )
                                } finally {
                                    setAgentStatus(null)
                                }
                                res.attachment?.let { att ->
                                    updateMessage(currentId) { it.copy(attachments = it.attachments + att) }
                                    persist(force = true)
                                }
                                if (res.error != null) {
                                    appendStep("$label · ${app.getString(R.string.tool_step_failed)}")
                                } else {
                                    appendStep("$label · ${app.getString(R.string.tool_step_uploaded)}")
                                }
                                toolTurns += ChatTurn(
                                    role = Role.TOOL,
                                    text = res.toolText,
                                    toolCallId = callId,
                                    toolName = name
                                )
                            }
                            continue
                        }
                        if (name == MediaReadTool.TOOL_READ_IMAGE ||
                            name == MediaReadTool.TOOL_READ_VIDEO ||
                            name == MediaReadTool.TOOL_READ_AUDIO
                        ) {
                            val app = getApplication<Application>()
                            val path = args.optString("path").trim()
                            val titleRes = when (name) {
                                MediaReadTool.TOOL_READ_IMAGE -> R.string.tool_step_read_image
                                MediaReadTool.TOOL_READ_VIDEO -> R.string.tool_step_read_video
                                else -> R.string.tool_step_read_audio
                            }
                            if (path.isBlank()) {
                                toolTurns += ChatTurn(Role.TOOL, "路径为空。", toolCallId = callId, toolName = name)
                            } else {
                                val label = toolLabel(titleRes, path.substringAfterLast('/'))
                                setAgentStatus(label)
                                _state.update { it.copy(searchStatus = null) }
                                val res = try {
                                    when (name) {
                                        MediaReadTool.TOOL_READ_IMAGE -> MediaReadTool.readImage(
                                            app, path, conversationId = conversation.id
                                        )
                                        MediaReadTool.TOOL_READ_VIDEO -> MediaReadTool.readVideo(
                                            app,
                                            path,
                                            args.optInt("max_frames", MediaReadTool.DEFAULT_VIDEO_FRAMES),
                                            conversationId = conversation.id
                                        )
                                        else -> MediaReadTool.readAudio(
                                            app, path, conversationId = conversation.id
                                        )
                                    }
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (e: Exception) {
                                    com.atomind.chat.data.files.MediaReadResult(
                                        "读取失败：${e.message ?: e.javaClass.simpleName}",
                                        error = true
                                    )
                                } finally {
                                    setAgentStatus(null)
                                }
                                appendStep(
                                    "$label · " + app.getString(
                                        if (res.error) R.string.tool_step_failed else R.string.tool_step_done
                                    )
                                )
                                if (res.attachments.isNotEmpty()) {
                                    mediaAttachments += res.attachments
                                    mediaSources += path
                                }
                                toolTurns += ChatTurn(
                                    role = Role.TOOL,
                                    text = res.toolText,
                                    toolCallId = callId,
                                    toolName = name
                                )
                            }
                            continue
                        }
                        if (name == VOICE_EMO_SPEC.name) {
                            val instruction = args.optString("instruction").trim()
                            if (instruction.isBlank()) {
                                toolTurns += ChatTurn(Role.TOOL, "语音表现提示为空。", toolCallId = callId, toolName = name)
                            } else {
                                updateMessage(currentId) { it.copy(voiceInstruction = instruction) }
                                appendStep(toolLabel(R.string.tool_title_voice, instruction))
                                toolTurns += ChatTurn(Role.TOOL, "已记录语音表现提示。", toolCallId = callId, toolName = name)
                            }
                            continue
                        }
                        if (name == AgentMemoryTool.TOOL_NAME) {
                            val liveSettings = _state.value.settings
                            if (!liveSettings.agentMemoryEnabled || liveSettings.incognito) {
                                appendStep(toolLabel(R.string.tool_title_memory, toolApp.getString(R.string.tool_step_disabled)))
                                toolTurns += ChatTurn(
                                    Role.TOOL,
                                    """{"ok":false,"note":"agent_memory is disabled or unavailable in incognito mode"}""",
                                    toolCallId = callId,
                                    toolName = name
                                )
                            } else {
                                val outcome = AgentMemoryTool.execute(memoryStore, args)
                                _state.update { it.copy(memories = memoryStore.list()) }
                                val stepTitleRes = when {
                                    !outcome.ok -> R.string.tool_title_memory
                                    outcome.action == "delete" -> R.string.tool_step_memory_deleted
                                    else -> R.string.tool_step_memory_updated
                                }
                                appendStep(toolLabel(stepTitleRes, outcome.summary))
                                toolTurns += ChatTurn(
                                    Role.TOOL,
                                    outcome.toolText,
                                    toolCallId = callId,
                                    toolName = name
                                )
                            }
                            continue
                        }
                        if (name == SkillTool.TOOL_NAME) {
                            val result = SkillTool.execute(args.toString(), skillStore.list())
                            appendStep(toolLabel(R.string.skills_page_title, args.optString("name")))
                            toolTurns += ChatTurn(Role.TOOL, result, toolCallId = callId, toolName = name)
                            continue
                        }
                        if (name == ShizukuShell.TOOL_NAME) {
                            val live = _state.value.settings
                            if (isRpConversation || !live.shizukuShellEnabled || live.shellPermissionMode == "off") {
                                toolTurns += ChatTurn(
                                    Role.TOOL,
                                    if (isRpConversation) "当前为角色扮演（酒馆）对话，Shizuku Shell 已禁用。" else "Shizuku Shell 当前未启用或 Shell 权限为「禁止」。",
                                    toolCallId = callId,
                                    toolName = name
                                )
                                continue
                            }
                            val cmd = args.optString("command").trim()
                            if (live.shellPermissionMode == "auto") {
                                val approval = reviewShellCommandRisk(cmd, provider, model)
                                if (!approval.first) {
                                    appendStep(toolLabel(R.string.tool_title_generic, "Shizuku 已拦截 · ${approval.second}"))
                                    toolTurns += ChatTurn(
                                        Role.TOOL,
                                        "[Shell 自动审批已拒绝] 风险原因：${approval.second}",
                                        toolCallId = callId,
                                        toolName = name
                                    )
                                    continue
                                }
                            }
                            val timeout = args.optLong("timeoutMs", ShizukuShell.DEFAULT_TIMEOUT_MS)
                            val result = ShizukuShell.execute(toolApp, cmd, timeout)
                            val formatted = with(ShizukuShell) { result.asToolText() }
                            appendStep(toolLabel(R.string.tool_title_generic, "Shizuku: ${cmd.take(28)}"))
                            toolTurns += ChatTurn(Role.TOOL, formatted, toolCallId = callId, toolName = name)
                            continue
                        }
                        if (name == DeepSeekSearch.spec.name && !searchReady) {
                            appendStep(toolLabel(R.string.tool_title_web_search, getApplication<Application>().getString(R.string.tool_step_disabled)))
                            toolTurns += ChatTurn(
                                Role.TOOL,
                                "联网搜索当前已关闭，不能调用 web_search。请直接根据已有上下文回答。",
                                toolCallId = callId,
                                toolName = name
                            )
                            continue
                        }
                        if (name == CONTEXT_SEARCH_SPEC.name && !hasCtx) {
                            appendStep(toolLabel(R.string.tool_title_context_search, getApplication<Application>().getString(R.string.tool_step_unavailable)))
                            toolTurns += ChatTurn(
                                Role.TOOL,
                                "早期对话检索当前不可用。",
                                toolCallId = callId,
                                toolName = name
                            )
                            continue
                        }
                        if (name == SEARCH_HISTORY_SPEC.name && !hasHistory) {
                            appendStep(toolLabel(R.string.tool_title_search_history, args.optString("query").trim()) + " · " + getApplication<Application>().getString(R.string.tool_step_no_results))
                            toolTurns += ChatTurn(
                                Role.TOOL,
                                "本会话没有往期搜索记录。",
                                toolCallId = callId,
                                toolName = name
                            )
                            continue
                        }
                        if (name != DeepSeekSearch.spec.name &&
                            name != CONTEXT_SEARCH_SPEC.name &&
                            name != SEARCH_HISTORY_SPEC.name
                        ) {
                            appendStep(toolLabel(R.string.tool_title_generic, name))
                            toolTurns += ChatTurn(Role.TOOL, "未知工具：$name", toolCallId = callId, toolName = name)
                            continue
                        }
                        val query = args.optString("query").trim()
                        val isReverseImageSearch = name == DeepSeekSearch.spec.name &&
                            searchRoute == "deepseek" &&
                            DeepSeekSearch.parseType(args) == DeepSeekSearch.TYPE_IMAGE_TO_IMAGE &&
                            !DeepSeekSearch.parseImageUrl(args).isNullOrBlank()
                        if (query.isBlank() && !isReverseImageSearch) {
                            toolTurns += ChatTurn(Role.TOOL, "搜索词为空。", toolCallId = callId, toolName = name)
                            continue
                        }
                        if (name == SEARCH_HISTORY_SPEC.name) {
                            appendStep(toolLabel(R.string.tool_title_search_history, query))
                            val found = searchHistory(conversation, query)
                            toolTurns += ChatTurn(
                                role = Role.TOOL,
                                text = found,
                                toolCallId = callId,
                                toolName = name
                            )
                            continue
                        }
                        if (name == CONTEXT_SEARCH_SPEC.name) {
                            val found = ContextIndex.search(getApplication<Application>().filesDir, conversation.id, query)
                            appendStep(toolLabel(R.string.tool_title_context_search, query))
                            toolTurns += ChatTurn(
                                role = Role.TOOL,
                                text = found.ifBlank { "（早期对话里没有找到相关内容）" },
                                toolCallId = callId,
                                toolName = name
                            )
                            continue
                        }
                        val searchLabel = toolLabel(R.string.tool_title_web_search, query)
                        setAgentStatus(searchLabel)
                        val searchCount = if (args.has("count")) {
                            DeepSeekSearch.parseCount(args).coerceIn(1, 50)
                        } else {
                            _state.value.settings.searchCount.coerceIn(1, 50)
                        }
                        val hitsResult = runCatching {
                            when (searchRoute) {
                                "deepseek" -> {
                                    val st = searchTarget ?: error("DeepSeek 搜索 API Key 未配置")
                                    DeepSeekSearch.search(
                                        target = st,
                                        query = query,
                                        count = searchCount,
                                        oriQuestion = oriQuestion,
                                        needContent = DeepSeekSearch.parseNeedContent(args),
                                        type = DeepSeekSearch.parseType(args),
                                        imageUrl = DeepSeekSearch.parseImageUrl(args)
                                    )
                                }
                                "bing_free" -> {
                                    val reqType = DeepSeekSearch.parseType(args)
                                    if (reqType != DeepSeekSearch.TYPE_TEXT) {
                                        error("当前搜索引擎（Bing 免费搜索）仅支持 text 网页搜索，不支持 $reqType 图片搜索。请在 设置 → 联网搜索 切换为 DeepSeek Search，或改用文本搜索。")
                                    }
                                    BingFreeSearch.search(query = query, count = searchCount.coerceIn(1, 20))
                                }
                                else -> {
                                    val reqType = DeepSeekSearch.parseType(args)
                                    if (reqType != DeepSeekSearch.TYPE_TEXT) {
                                        error("当前搜索引擎（$searchRoute）仅支持 text 网页搜索，不支持 $reqType 图片搜索。请在 设置 → 联网搜索 切换为 DeepSeek Search，或改用文本搜索。")
                                    }
                                    MultiSearchClient.search(
                                        route = searchRoute,
                                        baseUrl = _state.value.settings.searchBaseUrl,
                                        apiKey = _state.value.settings.searchApiKey,
                                        query = query,
                                        count = searchCount.coerceIn(1, 20)
                                    )
                                }
                            }
                        }
                        val hits = hitsResult.getOrElse { emptyList() }
                        setAgentStatus(null)
                        val failed = hitsResult.isFailure
                        val countLine = toolLabel(
                            R.string.tool_title_web_search,
                            query + " · " +
                                (if (failed) {
                                    getApplication<Application>().getString(R.string.tool_step_failed)
                                } else {
                                    getApplication<Application>().getString(R.string.tool_step_done) + " · ${hits.size}"
                                })
                        )
                        appendStep(countLine)
                        searchLog.append(countLine).append('\n')
                        DeepSeekSearch.citations(hits)?.let { citations = it }
                        if (hits.isNotEmpty()) {
                            updateMessage(currentId) { it.copy(citations = citations ?: it.citations) }
                        }
                        val toolText = if (failed) {
                            "联网搜索失败：" + (hitsResult.exceptionOrNull()?.message?.take(160) ?: "unknown error")
                        } else {
                            DeepSeekSearch.toolResult(hits)
                        }
                        toolTurns += ChatTurn(
                            role = Role.TOOL,
                            text = toolText,
                            toolCallId = callId,
                            toolName = name
                        )
                        _state.update { it.copy(searchStatus = null) }
                        setAgentStatus(null)
                    }
                    if (mediaAttachments.isNotEmpty()) {
                        // Media rides on an internal user turn right after the tool results: every
                        // protocol accepts image/audio parts on role=user, never on role=tool.
                        val mediaTurnText = mediaSources.joinToString("\n") { "[tool_media: $it]" }
                        toolTurns += ChatTurn(
                            role = Role.USER,
                            text = mediaTurnText,
                            attachments = mediaAttachments.toList()
                        )
                    }
                    // Persist the real tool protocol in the conversation, before the final
                    // assistant placeholder: assistant(tool_calls) -> tool(result) -> final answer.
                    // Later turns replay it through buildTurns, so the model sees the pages at the
                    // exact point where it searched instead of a synthetic trailing message.
                    if (_state.value.conversation?.id == conversation.id) {
                        val callMessage = ChatMessage(
                            id = java.util.UUID.randomUUID().toString(),
                            role = Role.ASSISTANT,
                            text = "",
                            toolCalls = assistantTurn.toolCalls,
                            createdAt = System.currentTimeMillis(),
                            internal = true
                        )
                        val resultMessages = toolTurns
                            .filter { it.role == Role.TOOL }
                            .map { turn ->
                                ChatMessage(
                                    id = java.util.UUID.randomUUID().toString(),
                                    role = Role.TOOL,
                                    text = turn.text,
                                    toolCallId = turn.toolCallId,
                                    toolName = turn.toolName,
                                    createdAt = System.currentTimeMillis(),
                                    internal = true
                                )
                            }
                        // The internal media user turn is persisted WITHOUT its attachments: the
                        // files are consumed by the very next request and then deleted, so replaying
                        // them later would send dead paths or megabytes of base64 to text-only models.
                        val mediaMessages = toolTurns
                            .filter { it.role == Role.USER }
                            .map { turn ->
                                ChatMessage(
                                    id = java.util.UUID.randomUUID().toString(),
                                    role = Role.USER,
                                    text = turn.text,
                                    createdAt = System.currentTimeMillis(),
                                    internal = true
                                )
                            }
                        mutate { conv ->
                            if (conv.id != conversation.id) {
                                conv
                            } else {
                                val insertAt = conv.messages.indexOfFirst { it.id == currentId }
                                    .takeIf { it >= 0 } ?: conv.messages.size
                                conv.copy(
                                    messages = conv.messages.take(insertAt) +
                                        (listOf(callMessage) + resultMessages + mediaMessages) +
                                        conv.messages.drop(insertAt),
                                    updatedAt = System.currentTimeMillis()
                                )
                            }
                        }
                    }
                    pendingTurns = pendingTurns + assistantTurn + toolTurns

                    // A tool round is not user-visible output: the search steps already live in
                    // the reasoning block, so keep the same assistant message across rounds and
                    // drop only this round's prose (which was merely "let me search..." chatter).
                    textBuffer.setLength(0)
                    speechBuffer.setLength(0)
                    speechStarted = false
                    updateMessage(currentId) {
                        it.copy(text = "", reasoning = reasoningBuffer.toString(), citations = citations ?: it.citations)
                    }
                    persist()
                }
                val body = textBuffer.toString()
                val reasoning = reasoningBuffer.toString()
                // A blank reply is a failure state, not a reason to silently delete the bubble.
                // Keep the placeholder and put a visible error under it.
                if (body.isBlank() && reasoning.isBlank()) {
                    val message = finishWarning
                        ?: getApplication<Application>().getString(R.string.chat_empty_response)
                    updateMessage(currentId) {
                        it.copy(text = "", reasoning = null, error = message, stopped = false)
                    }
                } else {
                    updateMessage(currentId) {
                        it.copy(
                            text = body,
                            reasoning = reasoning,
                            citations = citations ?: it.citations,
                            searchTrace = searchLog.toString().ifBlank { null },
                            error = finishWarning ?: it.error
                        )
                    }
                    if (body.isNotBlank() && _state.value.settings.autoSpeak &&
                        currentId != lastAutoSpokenId
                    ) {
                        lastAutoSpokenId = currentId
                        speakMessageTts(currentId, body)
                    }
                }
            } catch (_: CancellationException) {
                updateMessage(currentId) {
                    it.copy(
                        stopped = true,
                        text = textBuffer.toString(),
                        reasoning = reasoningBuffer.toString().ifBlank { it.reasoning }
                    )
                }
            } catch (e: Exception) {
                updateMessage(currentId) {
                    it.copy(
                        text = textBuffer.toString(),
                        reasoning = reasoningBuffer.toString().ifBlank { it.reasoning },
                        error = e.message?.takeIf { message -> message.isNotBlank() } ?: "Request failed"
                    )
                }
            } finally {
                val conv = _state.value.conversation
                val used = conv?.let { ContextBudget.conversationTokens(it, systemPrompt) } ?: 0
                val limit = ContextBudget.effectiveBudget(model.contextWindow)
                _state.update {
                    it.copy(
                        generating = false,
                        streamingMessageId = null,
                        searchStatus = null,
                        agentStatus = null,
                        contextUsed = used,
                        contextLimit = limit
                    )
                }
                if (liveReply.value.messageId == currentId) liveReply.value = LiveReply()
                persist(force = true)
                // Tool media attachments are consumed by the request rounds above; drop the
                // per-turn copies so they never accumulate in app-private storage.
                runCatching { File(getApplication<Application>().filesDir, TOOL_MEDIA_DIR).deleteRecursively() }
            }
        }
    }

    /**
     * Asks the same model for a short conversation title after the first exchange. Runs as a
     * separate request so it never touches the visible generation state, and it is skipped for
     * incognito chats (nothing about them may be persisted) and for already titled chats.
     */
    /** Network hiccups that are worth another round instead of surfacing as a failed reply. */
    private fun isTransientNetworkError(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is StreamFailure) return false
            if (current is ApiException) {
                // 0 = transport failure (connect/read/TLS). Quota, auth and other 4xx responses
                // are final and must be shown immediately instead of being retried away.
                val code = current.statusCode
                return code == 0 || code == 408 || code == 409 || code == 425 ||
                    code == 429 || code >= 500
            }
            when (current) {
                is java.net.SocketException,
                is java.net.SocketTimeoutException,
                is java.io.InterruptedIOException,
                is java.io.EOFException,
                is javax.net.ssl.SSLException,
                is java.nio.channels.ClosedChannelException -> return true
            }
            val message = current.message?.lowercase().orEmpty()
            if (message.contains("abort") || message.contains("reset") ||
                message.contains("broken pipe") || message.contains("software caused") ||
                message.contains("unexpected end") || message.contains("timeout") ||
                message.contains("stream was")
            ) return true
            current = current.cause
        }
        return false
    }

    /**
     * Some vendors end a stream "successfully" while the payload says the answer was cut off or
     * rejected. Treat those as visible errors instead of a silent successful completion.
     */
    private fun finishWarningFor(reason: String?): String? {
        if (reason.isNullOrBlank()) return null
        val normalized = reason.lowercase()
        if (normalized in setOf(
                "stop", "end_turn", "stop_sequence", "tool_use", "tool_calls", "completed"
            )
        ) return null
        val app = getApplication<Application>()
        return if (normalized in setOf("length", "max_tokens")) {
            app.getString(R.string.chat_finish_truncated, reason)
        } else {
            app.getString(R.string.chat_finish_interrupted, reason)
        }
    }

    private fun maybeAutoTitle(conversationId: String, provider: ProviderConfig, model: ModelInfo) {
        if (_state.value.settings.incognito) return
        viewModelScope.launch {
            val conv = if (_state.value.conversation?.id == conversationId) {
                _state.value.conversation
            } else {
                conversationStore.load(conversationId)
            } ?: return@launch
            if (conv.title.isNotBlank()) return@launch
            if (conv.messages.count { it.role == Role.USER } != 1) return@launch
            val firstUser = conv.messages.firstOrNull { it.role == Role.USER }?.text?.trim()
                ?.take(600)?.takeIf { it.isNotBlank() } ?: return@launch

            val settingsNow = _state.value.settings
            val (titleProvider, titleModel) = resolveAuxiliaryModel(
                settingsNow.titleProviderId,
                settingsNow.titleModelId,
                provider,
                model
            )
            val request = ChatRequest(
                provider = titleProvider,
                model = titleModel,
                systemPrompt = TITLE_SYSTEM_PROMPT,
                turns = listOf(
                    ChatTurn(
                        role = Role.USER,
                        text = firstUser
                    )
                ),
                effortId = null,
            )
            val builder = StringBuilder()
            var lastStreamed = ""
            try {
                ProviderRegistry.create(titleProvider).stream(request).collect { event ->
                    if (event is StreamEvent.Text) {
                        builder.append(event.delta)
                        val partial = builder.toString().lineSequence().firstOrNull().orEmpty()
                            .trim()
                            .trim('"', '\'', '“', '”', '‘', '’', '「', '」')
                            .trim()
                            .let { limitTitleHalfWidth(it) }
                        if (partial.isNotBlank() && partial != lastStreamed) {
                            lastStreamed = partial
                            if (_state.value.conversation?.id == conversationId) {
                                _state.update { st -> st.copy(conversation = st.conversation?.copy(title = partial)) }
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                return@launch
            } catch (_: Exception) {
                return@launch
            }
            val title = builder.toString().lineSequence().firstOrNull().orEmpty()
                .trim()
                .trim('"', '\'', '“', '”', '‘', '’', '「', '」')
                .trim()
                .let { limitTitleHalfWidth(it) }
            if (title.isBlank()) return@launch
            val stored = conversationStore.load(conversationId) ?: return@launch
            conversationStore.save(stored.copy(title = title, updatedAt = System.currentTimeMillis()))
            if (_state.value.conversation?.id == conversationId) {
                _state.update { st -> st.copy(conversation = st.conversation?.copy(title = title)) }
            }
            reloadSummaries()
        }
    }

    private suspend fun reviewShellCommandRisk(
        command: String,
        fallbackProvider: ProviderConfig,
        fallbackModel: ModelInfo
    ): Pair<Boolean, String> {
        val lower = command.lowercase()
        val obviousDanger = listOf(
            "rm -rf /", "rm -rf ~", "rm -rf /*", "mkfs.", "dd if=",
            ":(){:|:&};:", "chmod -r 777 /", "shutdown", "reboot", "format "
        ).firstOrNull { lower.contains(it) }
        if (obviousDanger != null) return false to "命中高危命令特征：$obviousDanger"
        val settingsNow = _state.value.settings
        val (auxProvider, auxModel) = resolveAuxiliaryModel(
            settingsNow.approvalProviderId,
            settingsNow.approvalModelId,
            fallbackProvider,
            fallbackModel
        )
        val sys = "你是手机端 Shell 安全审批员。判断给定命令是否安全（允许常规文件读写、查询、Python脚本、curl等）；仅拒绝破坏系统、批量删根目录、窃取隐私密钥、关机重启或明显恶意命令。只输出一行：ALLOW 或 DENY: 简短原因。"
        val req = ChatRequest(
            provider = auxProvider,
            model = auxModel,
            systemPrompt = sys,
            turns = listOf(ChatTurn(role = Role.USER, text = command.take(1500))),
            effortId = null,
            tools = emptyList()
        )
        val out = StringBuilder()
        val ok = runCatching {
            ProviderRegistry.create(auxProvider).stream(req).collect { ev ->
                if (ev is StreamEvent.Text) out.append(ev.delta)
            }
        }.isSuccess
        if (!ok) return false to "审批模型调用失败"
        val firstLine = out.toString().lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        return if (firstLine.startsWith("DENY", ignoreCase = true)) {
            val reason = firstLine.substringAfter(":", "").substringAfter("：", "").trim().ifBlank { "高风险命令" }
            false to reason
        } else {
            true to ""
        }
    }

    fun persistNow() = persist(force = true)

    fun supportedInputs(model: ModelInfo?): Set<InputModality> = model?.inputs ?: setOf(InputModality.TEXT)

    /** Wipes every saved conversation but keeps providers, presets and settings. */
    fun clearAllConversations() {
        _state.value.summaries.forEach { ContextIndex.delete(getApplication<Application>().filesDir, it.id) }
        genJob?.cancel()
        _state.value.summaries.forEach { conversationStore.delete(it.id) }
        conversationStore.clearCache()
        memoryStore.clear()
        compactedMemorySnapshots.clear()
        _state.update {
            it.copy(
                summaries = emptyList(),
                memories = emptyList(),
                conversation = null,
                generating = false,
                pending = emptyList()
            )
        }
        saveSettings { it.copy(lastConversationId = "") }
        newConversation()
    }

    fun deleteAllData() {
        settingsStore.set(AppSettings())
        _state.value.summaries.forEach { conversationStore.delete(it.id) }
        memoryStore.clear()
        LinuxSandbox.clearSessions(getApplication<Application>())
        LinuxSandbox.applyPolicy(enabled = true, deleted = false)
        compactedMemorySnapshots.clear()
        _state.update {
            it.copy(
                settings = AppSettings(),
                summaries = emptyList(),
                memories = emptyList(),
                modelsByProvider = emptyMap(),
                conversation = null,
                pending = emptyList(),
                screen = Screen.Onboarding
            )
        }
        refreshSandboxInfo()
    }

    override fun onCleared() {
        super.onCleared()
        genJob?.cancel()
        commandJob?.cancel()
        sandboxJob?.cancel()
    }
}

/** Raised after a provider reports a terminal error event; never retried. */
private class StreamFailure(message: String) : Exception(message)

/** Outcome of one `/compact` summary request: either a validated summary or a real error. */
private data class SummaryOutcome(
    val summary: String? = null,
    val error: String? = null
)

/** Resolved `/compact` fallback target, or the reason none can be used. */
private data class FallbackLookup(
    val target: Pair<ProviderConfig, ModelInfo>? = null,
    val reason: String = ""
)

/**
 * Limits a title to [maxUnits] half-width cells. Characters below U+2E80 (ASCII, Latin, kana,
 * punctuation) count as 1; CJK ideographs and full-width forms count as 2. Truncates at the first
 * character that would overflow (iterates chars, so a surrogate pair counts as two units).
 */
internal fun limitTitleHalfWidth(text: String, maxUnits: Int = 20): String {
    if (maxUnits <= 0) return ""
    var units = 0
    val out = StringBuilder()
    for (ch in text) {
        val width = if (ch.code < 0x2E80) 1 else 2
        if (units + width > maxUnits) break
        out.append(ch)
        units += width
    }
    return out.toString()
}
