package com.atomind.chat.data.model

import kotlinx.serialization.Serializable

@Serializable
data class SystemPromptPreset(
    val id: String,
    val name: String,
    val content: String
)

/** Default official DashScope Qwen TTS system voice. */
const val QWEN_DEFAULT_VOICE_ID = "longanhuan_v3.1"
const val QWEN_DEFAULT_VOICE_NAME = "龙安欢"

/** Default direct link of the Linux rootfs archive (GitHub Release asset of Atomind). */
const val DEFAULT_SANDBOX_ROOTFS_URL =
    "https://github.com/GG915GG/Atomind/releases/latest/download/linux-rootfs.tar.xz"

/** A DashScope voice-enrollment result bound to the model it was created for. */
@Serializable
data class TtsVoicePreset(
    val id: String,
    val name: String,
    val model: String,
    val voiceId: String,
    val createdAt: Long = 0L
)

@Serializable
data class AppSettings(
    val providers: List<ProviderConfig> = emptyList(),
    val activeProviderId: String = "",
    val activeModelId: String = "",
    /** Models the user pinned in Settings → Models; only these are offered in the chat picker. */
    val pinnedModels: Map<String, String> = emptyMap(),
    /** providerId -> model ids ticked on the provider page; absent/empty means every model. */
    val enabledModels: Map<String, List<String>> = emptyMap(),
    /** providerIds whose models are listed in the chat model sheet; empty means every provider. */
    /** Providers ticked in Settings for the chat model sheet; empty + configured=false means "all". */
    val chatProviders: List<String> = emptyList(),
    val chatProvidersConfigured: Boolean = false,
    /** Reasoning level used last time, inherited by the next new chat. */
    val activeEffortId: String = "",
    /** AccentKey name: GREEN / BLUE / PURPLE / ROSE / ORANGE / TEAL / GOLD / GRAPHITE. */
    val accent: String = "GREEN",
    /** SYSTEM / LIGHT / DARK. */
    val themeMode: String = "SYSTEM",
    /** Parallel design language: "warm" (Warm Atelier) or "aurora" (Aurora). */
    val designStyle: String = "warm",
    /** How the assistant addresses the user; also used in the home greeting. */
    val userNickname: String = "",
    /** Free-form description of the user appended to the system prompt. */
    val userPersona: String = "",
    /**
     * Absolute path of the user's local avatar copy (filesDir/avatars/user_avatar_*.jpg).
     * Display-only: it is never appended to the system prompt or sent in any API request.
     */
    val userAvatarPath: String = "",
    /** Pure black background + liquid-glass controls, regardless of the theme slider. */
    val pureBlack: Boolean = false,
    /** BCP-47 tag, empty = follow the system. */
    val language: String = "",
    val defaultSystemPrompt: String = "",
    val systemPromptPresets: List<SystemPromptPreset> = emptyList(),
    /** Incognito chats live only in memory: never written to disk, gone when the app exits. */
    val incognito: Boolean = false,
    /** Read assistant replies aloud with the system TTS engine. */
    val readAloud: Boolean = false,
    /** Automatically speak the final assistant reply when it finishes. */
    val autoSpeak: Boolean = false,
    /** DeepSeek TTS voice: stella (female) or tide (male). */
    val ttsVoice: String = "stella",
    /** deepseek = fixed DeepSeek /tools/tts; local = OpenAI-compatible; qwen = DashScope Qwen TTS. */
    val ttsRoute: String = "deepseek",
    val localTtsBaseUrl: String = "",
    val localTtsModel: String = "FunAudioLLM/CosyVoice2-0.5B",
    val localTtsVoice: String = "FunAudioLLM/CosyVoice2-0.5B:alex",
    /** Skip closed full-width or half-width parentheses (and their contents) before TTS. */
    val ttsSkipParentheses: Boolean = false,
    /** Qwen/DashScope TTS has its own key; the LLM/DeepSeek keys are never reused or changed. */
    val qwenTtsApiKey: String = "",
    val qwenTtsBaseUrl: String = "https://dashscope.aliyuncs.com",
    val qwenTtsModel: String = "qwen-audio-3.1-tts-flash",
    val qwenTtsVoice: String = QWEN_DEFAULT_VOICE_ID,
    val qwenTtsVoices: List<TtsVoicePreset> = listOf(
        TtsVoicePreset(
            id = "builtin-longanhuan",
            name = QWEN_DEFAULT_VOICE_NAME,
            model = "qwen-audio-3.1-tts-flash",
            voiceId = QWEN_DEFAULT_VOICE_ID
        )
    ),
    /** manual | happy | sad | angry | gentle | excited | custom | auto */
    val qwenTtsEmotion: String = "manual",
    val qwenTtsInstruction: String = "",
    val qwenTtsRate: Float = 1.0f,
    val qwenTtsPitch: Float = 1.0f,
    val qwenTtsVolume: Int = 50,
    val qwenTtsStream: Boolean = true,
    /** providerId/modelId -> extra thinking effort ids added to that model. */
    val modelEfforts: Map<String, List<String>> = emptyMap(),
    /** How many web pages the search tool asks for when the model does not say. */
    val searchCount: Int = 10,
    /** "bing_free" (built-in free Bing search) or "deepseek" (official Search API). */
    val searchRoute: String = "bing_free",
    /** Base URL of the DeepSeek search route; empty falls back to a DeepSeek LLM provider. */
    val searchBaseUrl: String = "https://api.deepseek.com",
    /** Dedicated key for the DeepSeek search route; empty reuses a configured DeepSeek LLM key. */
    val searchApiKey: String = "",
    /** Last web search switch state (inherited by newly created conversations). */
    val lastWebSearchEnabled: Boolean = false,
    /** "deepseek" (/v1/tools/asr), "openai" (/audio/transcriptions) or "custom" (OpenAI-compatible). */
    val asrRoute: String = "deepseek",
    /** ASR base URL; empty picks the route default (DeepSeek provider / OpenAI / custom required). */
    val asrBaseUrl: String = "",
    /** Dedicated ASR key; empty reuses the DeepSeek LLM provider key on the deepseek route. */
    val asrApiKey: String = "",
    /** Model name sent to OpenAI-compatible /audio/transcriptions endpoints. */
    val asrModel: String = "whisper-1",
    /** Fold old history into a summary automatically when the window gets tight. */
    val autoCompact: Boolean = true,
    /** Auto-compact trigger threshold ratio (0.30..0.95) of the effective window. */
    val autoCompactRatio: Float = 0.8f,
    /** Auto-compact mode: "percent" (use selected model context window %) or "tokens" (fixed token count). */
    val autoCompactMode: String = "percent",
    /** Auto-compact token threshold when mode="tokens" (0 = disable auto-compact). */
    val autoCompactMaxTokens: Int = 32_000,
    /** Fraction of the effective window kept verbatim after compaction (0.05..0.50). */
    val autoCompactRetainRatio: Float = 0.16f,
    /** Dedicated model for context compaction (empty = follow current conversation model). */
    val compactProviderId: String = "",
    val compactModelId: String = "",
    /** Dedicated model for conversation title generation (empty = follow current conversation model). */
    val titleProviderId: String = "",
    val titleModelId: String = "",
    /** Dedicated model for Shell auto-mode risk approval (empty = follow current conversation model). */
    val approvalProviderId: String = "",
    val approvalModelId: String = "",
    /** Show a quick manual compact button in the chat top bar (slash command /compact always works). */
    val showCompactButton: Boolean = true,
    /** Show a snackbar toast when RP worldbook keyword entries are triggered. */
    val rpWorldbookToastEnabled: Boolean = true,
    /** Allow the model to save and recall compact cross-session long-term memories. */
    val agentMemoryEnabled: Boolean = true,
    /** Append the current local date/time to the system prompt of every request. */
    val sendCurrentTime: Boolean = false,
    /** "keyboard" puts the text button on the left of the assistant orb, "open" puts the app button there. */
    val overlayLeftAction: String = "keyboard",
    val showTokenUsage: Boolean = true,
    val showReasoning: Boolean = true,
    /** "katex" (web) or "native" (jlatexmath drawables). */
    val mathRenderer: String = "native",
    val sendOnEnter: Boolean = false,
    val hapticFeedback: Boolean = true,
    /** Spin the atom glyph even when nothing is happening (default: only while thinking / listening). */
    val atomSpinAlways: Boolean = false,
    val lastConversationId: String = "",
    /** Cached model lists per provider so the picker is instant offline: providerId -> JSON-encoded models. */
    val modelCache: Map<String, String> = emptyMap(),
    /** Version of the bundled model catalogue; bumping it drops stale cached capabilities. */
    val catalogVersion: Int = 0,
    /** True once the user has completed or skipped the first-run onboarding tour. */
    val onboardingCompleted: Boolean = false,
    /** Let the model use the built-in Linux sandbox (bash / submit / read_* tools). Default on. */
    val sandboxEnabled: Boolean = true,
    /** The user deleted the installed rootfs; stays true until it is restored from repo/asset. */
    val sandboxDeleted: Boolean = false,
    /** Direct URL of linux-rootfs.tar.xz used to restore the sandbox after deletion. */
    val sandboxRootfsUrl: String = DEFAULT_SANDBOX_ROOTFS_URL,
    /** Enable the SillyTavern-compatible RP character card & lorebook module. Default on. */
    val rpEnabled: Boolean = true,
    /** True after the user uninstalls/clears RP module data from Settings. */
    val rpUninstalled: Boolean = false,
    /** True = isolated /workspace per conversation; false = shared /workspace across chats. */
    val sandboxIsolateSessions: Boolean = true,
    /** Optional symbolic Shizuku host-shell tool support (off by default). */
    val shizukuShellEnabled: Boolean = false,
    /** Shell command permission level: "off" (disabled), "auto" (aux model reviews risk), "full" (allow all). */
    val shellPermissionMode: String = "full",
    /** Modular plugin switches (core stays lean; heavy features can be mounted/unmounted anytime). */
    val moduleTranslateEnabled: Boolean = true,
    val moduleSkillsEnabled: Boolean = true,
    val moduleMemoryEnabled: Boolean = true
)
