package com.atomind.chat.data.provider

/**
 * Unified preset catalogues for TTS, ASR, and Web Search services.
 * Mirrors the LLM ProviderRegistry style so all 4 API settings pages share
 * a consistent preset-picker + protocol-driven UX.
 */
enum class ServiceKind { TTS, ASR, SEARCH }

enum class TtsProtocol { DEEPSEEK, QWEN, OPENAI_SPEECH }

enum class AsrProtocol { DEEPSEEK_ASR, OPENAI_TRANSCRIPTIONS, WHISPER_CPP }

enum class SearchProtocol {
    BING_HTML,
    DEEPSEEK_SEARCH,
    TAVILY,
    SERPER,
    BRAVE,
    EXA,
    BOCHA,
    SEARXNG,
    JINA_SEARCH,
    ZHIPU_WEB_SEARCH,
    CUSTOM
}

data class ServicePreset(
    val id: String,
    val kind: ServiceKind,
    val name: String,
    val protocolTag: String,
    val route: String,
    val baseUrl: String,
    val defaultModel: String = "",
    val defaultVoice: String = "",
    val needsKey: Boolean = true,
    val recommended: Boolean = false,
    val docsUrl: String = "",
    val note: String = "",
    val searchAliases: List<String> = emptyList()
)

object ServicePresets {

    val tts: List<ServicePreset> = listOf(
        ServicePreset(
            id = "tts-deepseek",
            kind = ServiceKind.TTS,
            name = "DeepSeek 语音合成",
            protocolTag = "DeepSeek",
            route = "deepseek",
            baseUrl = "https://api.deepseek.com",
            defaultVoice = "stella",
            needsKey = false,
            recommended = true,
            docsUrl = "https://api-docs.deepseek.com/zh-cn/guides/tts/",
            note = "自动复用 DeepSeek LLM 密钥",
            searchAliases = listOf("ds", "deepseek", "stella", "tide")
        ),
        ServicePreset(
            id = "tts-qwen",
            kind = ServiceKind.TTS,
            name = "阿里云 DashScope / Qwen",
            protocolTag = "DashScope",
            route = "qwen",
            baseUrl = "https://dashscope.aliyuncs.com",
            defaultModel = "qwen-audio-3.1-tts-flash",
            defaultVoice = "longanhuan_v3.1",
            needsKey = true,
            recommended = true,
            docsUrl = "https://help.aliyun.com/zh/model-studio/qwen-audio-tts-voice-list",
            note = "支持情绪控制与音色复刻",
            searchAliases = listOf("aliyun", "dashscope", "qwen", "通义", "百炼")
        ),
        ServicePreset(
            id = "tts-siliconflow",
            kind = ServiceKind.TTS,
            name = "硅基流动 SiliconFlow",
            protocolTag = "OpenAI 兼容",
            route = "local",
            baseUrl = "https://api.siliconflow.cn/v1",
            defaultModel = "FunAudioLLM/CosyVoice2-0.5B",
            defaultVoice = "FunAudioLLM/CosyVoice2-0.5B:alex",
            needsKey = true,
            recommended = true,
            docsUrl = "https://docs.siliconflow.cn/",
            note = "支持 CosyVoice2 / IndexTTS / FishSpeech",
            searchAliases = listOf("siliconflow", "sf", "cosyvoice", "硅基")
        ),
        ServicePreset(
            id = "tts-openai",
            kind = ServiceKind.TTS,
            name = "OpenAI TTS",
            protocolTag = "OpenAI",
            route = "local",
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini-tts",
            defaultVoice = "alloy",
            needsKey = true,
            docsUrl = "https://platform.openai.com/docs/guides/text-to-speech",
            note = "标准 /v1/audio/speech 协议",
            searchAliases = listOf("openai", "gpt", "alloy")
        ),
        ServicePreset(
            id = "tts-groq",
            kind = ServiceKind.TTS,
            name = "Groq TTS",
            protocolTag = "OpenAI 兼容",
            route = "local",
            baseUrl = "https://api.groq.com/openai/v1",
            defaultModel = "canopylabs/orpheus-v1-english",
            defaultVoice = "autumn",
            needsKey = true,
            docsUrl = "https://console.groq.com/docs/text-to-speech",
            note = "超低延迟，仅英文音色",
            searchAliases = listOf("groq", "orpheus")
        ),
        ServicePreset(
            id = "tts-custom",
            kind = ServiceKind.TTS,
            name = "自定义 OpenAI 兼容 TTS",
            protocolTag = "自定义",
            route = "local",
            baseUrl = "",
            defaultModel = "",
            defaultVoice = "",
            needsKey = false,
            note = "填任意兼容 /v1/audio/speech 的服务地址",
            searchAliases = listOf("custom", "local", "kokoro", "indextts", "本地")
        )
    )

    val asr: List<ServicePreset> = listOf(
        ServicePreset(
            id = "asr-deepseek",
            kind = ServiceKind.ASR,
            name = "DeepSeek 语音识别",
            protocolTag = "DeepSeek",
            route = "deepseek",
            baseUrl = "https://api.deepseek.com",
            needsKey = false,
            recommended = true,
            docsUrl = "https://api-docs.deepseek.com/zh-cn/guides/asr/",
            note = "留空自动复用 DeepSeek LLM 密钥",
            searchAliases = listOf("ds", "deepseek")
        ),
        ServicePreset(
            id = "asr-siliconflow",
            kind = ServiceKind.ASR,
            name = "硅基流动 SenseVoice",
            protocolTag = "OpenAI 兼容",
            route = "custom",
            baseUrl = "https://api.siliconflow.cn/v1",
            defaultModel = "FunAudioLLM/SenseVoiceSmall",
            needsKey = true,
            recommended = true,
            docsUrl = "https://docs.siliconflow.cn/docs/api/audio-transcriptions-post",
            note = "中文识别快且便宜，支持 Qwen3-ASR",
            searchAliases = listOf("siliconflow", "sensevoice", "硅基")
        ),
        ServicePreset(
            id = "asr-groq",
            kind = ServiceKind.ASR,
            name = "Groq Whisper",
            protocolTag = "OpenAI 兼容",
            route = "custom",
            baseUrl = "https://api.groq.com/openai/v1",
            defaultModel = "whisper-large-v3-turbo",
            needsKey = true,
            recommended = true,
            docsUrl = "https://console.groq.com/docs/speech-to-text",
            note = "极速转写，兼容 OpenAI",
            searchAliases = listOf("groq", "whisper")
        ),
        ServicePreset(
            id = "asr-openai",
            kind = ServiceKind.ASR,
            name = "OpenAI",
            protocolTag = "OpenAI",
            route = "openai",
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-transcribe",
            needsKey = true,
            docsUrl = "https://platform.openai.com/docs/guides/speech-to-text",
            note = "默认推荐 gpt-transcribe（whisper-1 即将下线）",
            searchAliases = listOf("openai", "whisper", "gpt")
        ),
        ServicePreset(
            id = "asr-zhipu",
            kind = ServiceKind.ASR,
            name = "智谱 GLM-ASR",
            protocolTag = "OpenAI 兼容",
            route = "custom",
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            defaultModel = "glm-asr-2512",
            needsKey = true,
            docsUrl = "https://docs.bigmodel.cn/",
            note = "单段不超过 30 秒",
            searchAliases = listOf("zhipu", "glm", "智谱")
        ),
        ServicePreset(
            id = "asr-faster-whisper",
            kind = ServiceKind.ASR,
            name = "faster-whisper 本地",
            protocolTag = "OpenAI 兼容",
            route = "custom",
            baseUrl = "http://127.0.0.1:8000/v1",
            defaultModel = "whisper-large-v3-turbo",
            needsKey = false,
            note = "自托管 faster-whisper-server",
            searchAliases = listOf("local", "faster", "whisper", "本地")
        ),
        ServicePreset(
            id = "asr-custom",
            kind = ServiceKind.ASR,
            name = "自定义 OpenAI 兼容 ASR",
            protocolTag = "自定义",
            route = "custom",
            baseUrl = "",
            defaultModel = "whisper-1",
            needsKey = false,
            note = "支持任何 /audio/transcriptions 接口",
            searchAliases = listOf("custom", "local", "自定义")
        )
    )

    val search: List<ServicePreset> = listOf(
        ServicePreset(
            id = "search-bing",
            kind = ServiceKind.SEARCH,
            name = "内置免费 Bing 搜索",
            protocolTag = "免 Key",
            route = "bing_free",
            baseUrl = "https://cn.bing.com",
            needsKey = false,
            recommended = true,
            note = "开箱即用，无需 API Key",
            searchAliases = listOf("bing", "free", "免费")
        ),
        ServicePreset(
            id = "search-deepseek",
            kind = ServiceKind.SEARCH,
            name = "DeepSeek 官方搜索",
            protocolTag = "DeepSeek",
            route = "deepseek",
            baseUrl = "https://api.deepseek.com",
            needsKey = false,
            recommended = true,
            docsUrl = "https://api-docs.deepseek.com/zh-cn/guides/search",
            note = "留空自动复用 DeepSeek LLM 密钥",
            searchAliases = listOf("ds", "deepseek")
        ),
        ServicePreset(
            id = "search-bocha",
            kind = ServiceKind.SEARCH,
            name = "博查 Bocha",
            protocolTag = "Bocha",
            route = "bocha",
            baseUrl = "https://api.bochaai.com/v1/web-search",
            needsKey = true,
            recommended = true,
            docsUrl = "https://open.bochaai.com/",
            note = "中文网页搜索质量高",
            searchAliases = listOf("bocha", "博查")
        ),
        ServicePreset(
            id = "search-tavily",
            kind = ServiceKind.SEARCH,
            name = "Tavily",
            protocolTag = "Tavily",
            route = "tavily",
            baseUrl = "https://api.tavily.com/search",
            needsKey = true,
            recommended = true,
            docsUrl = "https://docs.tavily.com/",
            note = "专为 AI Agent 优化的搜索 API",
            searchAliases = listOf("tavily", "ai")
        ),
        ServicePreset(
            id = "search-serper",
            kind = ServiceKind.SEARCH,
            name = "Serper (Google)",
            protocolTag = "Serper",
            route = "serper",
            baseUrl = "https://google.serper.dev/search",
            needsKey = true,
            docsUrl = "https://serper.dev/",
            note = "Google 搜索结果，X-API-KEY 鉴权",
            searchAliases = listOf("google", "serper")
        ),
        ServicePreset(
            id = "search-brave",
            kind = ServiceKind.SEARCH,
            name = "Brave Search",
            protocolTag = "Brave",
            route = "brave",
            baseUrl = "https://api.search.brave.com/res/v1/web/search",
            needsKey = true,
            docsUrl = "https://api.search.brave.com/",
            note = "独立索引，X-Subscription-Token 鉴权",
            searchAliases = listOf("brave")
        ),
        ServicePreset(
            id = "search-exa",
            kind = ServiceKind.SEARCH,
            name = "Exa",
            protocolTag = "Exa",
            route = "exa",
            baseUrl = "https://api.exa.ai/search",
            needsKey = true,
            docsUrl = "https://exa.ai/",
            note = "神经语义搜索",
            searchAliases = listOf("exa", "neural")
        ),
        ServicePreset(
            id = "search-zhipu",
            kind = ServiceKind.SEARCH,
            name = "智谱 Web Search",
            protocolTag = "智谱",
            route = "zhipu",
            baseUrl = "https://open.bigmodel.cn/api/paas/v4/web_search",
            needsKey = true,
            docsUrl = "https://docs.bigmodel.cn/",
            note = "GLM 生态联网搜索",
            searchAliases = listOf("zhipu", "glm", "智谱")
        ),
        ServicePreset(
            id = "search-jina",
            kind = ServiceKind.SEARCH,
            name = "Jina Search",
            protocolTag = "Jina",
            route = "jina",
            baseUrl = "https://s.jina.ai/",
            needsKey = true,
            docsUrl = "https://jina.ai/",
            note = "Markdown 友好结果",
            searchAliases = listOf("jina")
        ),
        ServicePreset(
            id = "search-searxng",
            kind = ServiceKind.SEARCH,
            name = "SearXNG 自托管",
            protocolTag = "SearXNG",
            route = "searxng",
            baseUrl = "",
            needsKey = false,
            docsUrl = "https://docs.searxng.org/",
            note = "需在实例配置开启 format=json",
            searchAliases = listOf("searxng", "selfhost", "自托管")
        ),
        ServicePreset(
            id = "search-custom",
            kind = ServiceKind.SEARCH,
            name = "自定义通用搜索 API",
            protocolTag = "自定义",
            route = "custom",
            baseUrl = "",
            needsKey = false,
            note = "支持 GET 模板（含 {query}）或自动尝试 POST JSON / GET ?q=",
            searchAliases = listOf("custom", "api", "自定义", "通用")
        )
    )

    fun byKind(kind: ServiceKind): List<ServicePreset> = when (kind) {
        ServiceKind.TTS -> tts
        ServiceKind.ASR -> asr
        ServiceKind.SEARCH -> search
    }
}
