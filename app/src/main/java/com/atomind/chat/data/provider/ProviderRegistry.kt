package com.atomind.chat.data.provider

import com.atomind.chat.data.model.Protocol
import com.atomind.chat.data.model.ProviderConfig

enum class PresetCategory {
    RECOMMENDED,
    INTERNATIONAL,
    CHINA,
    LOCAL,
    CUSTOM
}

data class ProviderPreset(
    val id: String,
    val name: String,
    val protocol: Protocol,
    val baseUrl: String,
    val category: PresetCategory = PresetCategory.INTERNATIONAL,
    val needsKey: Boolean = true,
    val keyHint: String = "",
    val docsUrl: String = "",
    val defaultModels: List<String> = emptyList(),
    val recommended: Boolean = false,
    val searchAliases: List<String> = emptyList(),
    val urlPlaceholder: Boolean = false
)

object ProviderRegistry {

    val presets: List<ProviderPreset> = listOf(
        // ---- International ----
        ProviderPreset(
            id = "openai",
            name = "OpenAI",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.openai.com/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "sk-…",
            docsUrl = "https://platform.openai.com/api-keys",
            defaultModels = listOf("gpt-4o", "gpt-4o-mini", "gpt-4.1", "o3-mini"),
            recommended = true,
            searchAliases = listOf("gpt", "chatgpt", "o3", "o4")
        ),
        ProviderPreset(
            id = "openai-responses",
            name = "OpenAI (Responses API)",
            protocol = Protocol.OPENAI_RESPONSES,
            baseUrl = "https://api.openai.com/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "sk-…",
            docsUrl = "https://platform.openai.com/docs/api-reference/responses",
            defaultModels = listOf("gpt-5", "gpt-4.1", "o3"),
            searchAliases = listOf("gpt-5", "responses", "openai")
        ),
        ProviderPreset(
            id = "anthropic",
            name = "Anthropic (Claude)",
            protocol = Protocol.ANTHROPIC,
            baseUrl = "https://api.anthropic.com/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "sk-ant-…",
            docsUrl = "https://console.anthropic.com/settings/keys",
            defaultModels = listOf("claude-sonnet-4-5", "claude-opus-4-5", "claude-haiku-4-5"),
            recommended = true,
            searchAliases = listOf("claude", "sonnet", "opus", "haiku")
        ),
        ProviderPreset(
            id = "gemini",
            name = "Google Gemini",
            protocol = Protocol.GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "AIza…",
            docsUrl = "https://aistudio.google.com/apikey",
            defaultModels = listOf("gemini-2.5-pro", "gemini-2.5-flash", "gemini-2.5-flash-lite"),
            recommended = true,
            searchAliases = listOf("google", "ai studio", "gemini")
        ),
        ProviderPreset(
            id = "xai",
            name = "xAI (Grok)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.x.ai/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "xai-…",
            docsUrl = "https://console.x.ai",
            defaultModels = listOf("grok-4", "grok-3", "grok-3-mini"),
            recommended = true,
            searchAliases = listOf("grok", "x.ai", "musk")
        ),
        ProviderPreset(
            id = "openrouter",
            name = "OpenRouter",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://openrouter.ai/api/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "sk-or-v1-…",
            docsUrl = "https://openrouter.ai/keys",
            defaultModels = listOf("openai/gpt-4o-mini", "anthropic/claude-sonnet-4", "google/gemini-2.5-flash"),
            recommended = true,
            searchAliases = listOf("router", "aggregator")
        ),
        ProviderPreset(
            id = "groq",
            name = "Groq",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.groq.com/openai/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "gsk_…",
            docsUrl = "https://console.groq.com/keys",
            defaultModels = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "qwen/qwen3-32b"),
            searchAliases = listOf("llama", "fast", "groq")
        ),
        ProviderPreset(
            id = "mistral",
            name = "Mistral",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.mistral.ai/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "…",
            docsUrl = "https://console.mistral.ai/api-keys",
            defaultModels = listOf("mistral-large-latest", "mistral-medium-latest", "magistral-medium-latest"),
            searchAliases = listOf("pixtral", "magistral", "codestral")
        ),
        ProviderPreset(
            id = "perplexity",
            name = "Perplexity",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.perplexity.ai",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "pplx-…",
            docsUrl = "https://www.perplexity.ai/settings/api",
            defaultModels = listOf("sonar-pro", "sonar", "sonar-reasoning-pro"),
            searchAliases = listOf("sonar", "search", "pplx")
        ),
        ProviderPreset(
            id = "cohere",
            name = "Cohere",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.cohere.com/compatibility/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "…",
            docsUrl = "https://dashboard.cohere.com/api-keys",
            defaultModels = listOf("command-a-03-2025", "command-r-plus-08-2024", "command-r-08-2024"),
            searchAliases = listOf("command", "aya")
        ),
        ProviderPreset(
            id = "together",
            name = "Together AI",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.together.xyz/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "…",
            docsUrl = "https://api.together.ai/settings/api-keys",
            defaultModels = listOf("meta-llama/Llama-3.3-70B-Instruct-Turbo", "deepseek-ai/DeepSeek-V3"),
            searchAliases = listOf("together", "llama")
        ),
        ProviderPreset(
            id = "fireworks",
            name = "Fireworks AI",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.fireworks.ai/inference/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "fw_…",
            docsUrl = "https://fireworks.ai/account/api-keys",
            defaultModels = listOf("accounts/fireworks/models/llama-v3p3-70b-instruct", "accounts/fireworks/models/deepseek-v3"),
            searchAliases = listOf("fireworks")
        ),
        ProviderPreset(
            id = "nvidia",
            name = "NVIDIA NIM",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://integrate.api.nvidia.com/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "nvapi-…",
            docsUrl = "https://build.nvidia.com",
            defaultModels = listOf("nvidia/llama-3.1-nemotron-70b-instruct", "meta/llama-3.3-70b-instruct"),
            searchAliases = listOf("nim", "nemotron", "nvapi")
        ),
        ProviderPreset(
            id = "azure-openai",
            name = "Azure OpenAI",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://<resource>.openai.azure.com/openai/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "…",
            docsUrl = "https://ai.azure.com",
            defaultModels = listOf("gpt-4o", "gpt-4.1"),
            searchAliases = listOf("azure", "microsoft"),
            urlPlaceholder = true
        ),
        ProviderPreset(
            id = "huggingface",
            name = "Hugging Face Router",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://router.huggingface.co/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "hf_…",
            docsUrl = "https://huggingface.co/settings/tokens",
            defaultModels = listOf("meta-llama/Llama-3.3-70B-Instruct", "Qwen/Qwen2.5-72B-Instruct"),
            searchAliases = listOf("hf", "huggingface", "hugging face")
        ),
        ProviderPreset(
            id = "vercel-ai",
            name = "Vercel AI Gateway",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://ai-gateway.vercel.sh/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "vck_…",
            docsUrl = "https://vercel.com/docs/ai-gateway",
            defaultModels = listOf("openai/gpt-4o-mini", "anthropic/claude-sonnet-4"),
            searchAliases = listOf("vercel", "gateway")
        ),
        ProviderPreset(
            id = "cerebras",
            name = "Cerebras",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.cerebras.ai/v1",
            category = PresetCategory.INTERNATIONAL,
            keyHint = "csk-…",
            docsUrl = "https://cloud.cerebras.ai",
            defaultModels = listOf("llama-3.3-70b", "qwen-3-32b"),
            searchAliases = listOf("cerebras", "fast")
        ),

        // ---- China ----
        ProviderPreset(
            id = "deepseek",
            name = "DeepSeek",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.deepseek.com/v1",
            category = PresetCategory.CHINA,
            keyHint = "sk-…",
            docsUrl = "https://platform.deepseek.com/api_keys",
            defaultModels = listOf("deepseek-chat", "deepseek-reasoner"),
            recommended = true,
            searchAliases = listOf("深度求索", "ds", "r1", "v3")
        ),
        ProviderPreset(
            id = "dashscope",
            name = "通义千问 / DashScope (Qwen)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            category = PresetCategory.CHINA,
            keyHint = "sk-…",
            docsUrl = "https://bailian.console.aliyun.com",
            defaultModels = listOf("qwen-plus", "qwen-max", "qwen3-235b-a22b"),
            recommended = true,
            searchAliases = listOf("alibaba", "aliyun", "bailian", "qwen", "通义", "千问", "百炼")
        ),
        ProviderPreset(
            id = "siliconflow",
            name = "硅基流动 (SiliconFlow)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.siliconflow.cn/v1",
            category = PresetCategory.CHINA,
            keyHint = "sk-…",
            docsUrl = "https://cloud.siliconflow.cn/account/ak",
            defaultModels = listOf("deepseek-ai/DeepSeek-V3", "deepseek-ai/DeepSeek-R1", "Qwen/Qwen3-32B"),
            recommended = true,
            searchAliases = listOf("siliconflow", "sf", "硅基", "硅基流动")
        ),
        ProviderPreset(
            id = "moonshot",
            name = "月之暗面 (Kimi / Moonshot)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.moonshot.cn/v1",
            category = PresetCategory.CHINA,
            keyHint = "sk-…",
            docsUrl = "https://platform.moonshot.cn/console/api-keys",
            defaultModels = listOf("kimi-k2-0905-preview", "moonshot-v1-128k"),
            recommended = true,
            searchAliases = listOf("kimi", "moonshot", "月之暗面")
        ),
        ProviderPreset(
            id = "zhipu",
            name = "智谱 (GLM / BigModel)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            category = PresetCategory.CHINA,
            keyHint = "…",
            docsUrl = "https://open.bigmodel.cn/usercenter/apikeys",
            defaultModels = listOf("glm-4.5", "glm-4.5-air", "glm-4-plus"),
            recommended = true,
            searchAliases = listOf("glm", "zhipu", "bigmodel", "智谱", "清言")
        ),
        ProviderPreset(
            id = "volcengine-ark",
            name = "豆包 / 火山方舟 (Volcengine Ark)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://ark.cn-beijing.volces.com/api/v3",
            category = PresetCategory.CHINA,
            keyHint = "…",
            docsUrl = "https://console.volcengine.com/ark",
            defaultModels = listOf("doubao-1-5-pro-32k-250115", "deepseek-v3-250324"),
            searchAliases = listOf("doubao", "volc", "ark", "bytedance", "豆包", "火山", "字节")
        ),
        ProviderPreset(
            id = "minimax",
            name = "MiniMax",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.minimax.chat/v1",
            category = PresetCategory.CHINA,
            keyHint = "…",
            docsUrl = "https://platform.minimaxi.com",
            defaultModels = listOf("MiniMax-Text-01", "abab6.5s-chat"),
            searchAliases = listOf("minimax", "海螺", "abab")
        ),
        ProviderPreset(
            id = "yi",
            name = "零一万物 (Yi)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.lingyiwanwu.com/v1",
            category = PresetCategory.CHINA,
            keyHint = "…",
            docsUrl = "https://platform.lingyiwanwu.com/apikeys",
            defaultModels = listOf("yi-lightning", "yi-large"),
            searchAliases = listOf("01", "yi", "lingyi", "零一万物")
        ),
        ProviderPreset(
            id = "baichuan",
            name = "百川 (Baichuan)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.baichuan-ai.com/v1",
            category = PresetCategory.CHINA,
            keyHint = "sk-…",
            docsUrl = "https://platform.baichuan-ai.com/console/apikey",
            defaultModels = listOf("Baichuan4-Turbo", "Baichuan4"),
            searchAliases = listOf("baichuan", "百川")
        ),
        ProviderPreset(
            id = "stepfun",
            name = "阶跃星辰 (StepFun)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.stepfun.com/v1",
            category = PresetCategory.CHINA,
            keyHint = "…",
            docsUrl = "https://platform.stepfun.com/interface-key",
            defaultModels = listOf("step-2-16k", "step-1-flash"),
            searchAliases = listOf("step", "stepfun", "阶跃", "跃问")
        ),
        ProviderPreset(
            id = "spark",
            name = "讯飞星火 (Spark)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://spark-api-open.xf-yun.com/v1",
            category = PresetCategory.CHINA,
            keyHint = "APIKey:APISecret",
            docsUrl = "https://console.xfyun.cn",
            defaultModels = listOf("4.0Ultra", "generalv3.5", "lite"),
            searchAliases = listOf("xfyun", "iflytek", "spark", "讯飞", "星火")
        ),
        ProviderPreset(
            id = "hunyuan",
            name = "腾讯混元 (Hunyuan)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api.hunyuan.cloud.tencent.com/v1",
            category = PresetCategory.CHINA,
            keyHint = "sk-…",
            docsUrl = "https://console.cloud.tencent.com/hunyuan/api-key",
            defaultModels = listOf("hunyuan-turbos-latest", "hunyuan-t1-latest"),
            searchAliases = listOf("tencent", "hunyuan", "腾讯", "混元")
        ),
        ProviderPreset(
            id = "qianfan",
            name = "百度千帆 (Qianfan)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://qianfan.baidubce.com/v2",
            category = PresetCategory.CHINA,
            keyHint = "bce-v3/…",
            docsUrl = "https://console.bce.baidu.com/qianfan/ais/console/apiKey",
            defaultModels = listOf("ernie-4.5-8k-preview", "deepseek-v3"),
            searchAliases = listOf("baidu", "ernie", "qianfan", "百度", "千帆", "文心")
        ),
        ProviderPreset(
            id = "modelscope",
            name = "魔搭 (ModelScope)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://api-inference.modelscope.cn/v1",
            category = PresetCategory.CHINA,
            keyHint = "ms-…",
            docsUrl = "https://modelscope.cn/my/myaccesstoken",
            defaultModels = listOf("Qwen/Qwen3-235B-A22B", "deepseek-ai/DeepSeek-V3"),
            searchAliases = listOf("modelscope", "ms", "魔搭")
        ),
        ProviderPreset(
            id = "infini-ai",
            name = "无问芯穹 (Infini-AI)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://cloud.infini-ai.com/maas/v1",
            category = PresetCategory.CHINA,
            keyHint = "sk-…",
            docsUrl = "https://cloud.infini-ai.com",
            defaultModels = listOf("deepseek-v3", "deepseek-r1"),
            searchAliases = listOf("infini", "无问芯穹")
        ),

        // ---- Local ----
        ProviderPreset(
            id = "ollama",
            name = "Ollama",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "http://127.0.0.1:11434/v1",
            category = PresetCategory.LOCAL,
            needsKey = false,
            docsUrl = "https://ollama.com",
            defaultModels = listOf("qwen3:8b", "llama3.2"),
            recommended = true,
            searchAliases = listOf("local", "localhost", "ollama", "本地")
        ),
        ProviderPreset(
            id = "lmstudio",
            name = "LM Studio",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "http://127.0.0.1:1234/v1",
            category = PresetCategory.LOCAL,
            needsKey = false,
            docsUrl = "https://lmstudio.ai",
            defaultModels = listOf("local-model"),
            searchAliases = listOf("local", "lmstudio", "lm studio", "本地")
        ),
        ProviderPreset(
            id = "llamacpp",
            name = "llama.cpp",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "http://127.0.0.1:8080/v1",
            category = PresetCategory.LOCAL,
            needsKey = false,
            docsUrl = "https://github.com/ggml-org/llama.cpp",
            defaultModels = listOf("local-model"),
            searchAliases = listOf("local", "llama.cpp", "llamacpp", "gguf", "本地")
        ),
        ProviderPreset(
            id = "vllm",
            name = "vLLM",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "http://127.0.0.1:8000/v1",
            category = PresetCategory.LOCAL,
            needsKey = false,
            docsUrl = "https://docs.vllm.ai",
            defaultModels = listOf("local-model"),
            searchAliases = listOf("local", "vllm", "self-hosted", "本地")
        ),

        // ---- Custom compatible endpoints ----
        ProviderPreset(
            id = "custom",
            name = "OpenAI Compatible (Custom)",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "https://",
            category = PresetCategory.CUSTOM,
            needsKey = false,
            searchAliases = listOf("custom", "openai", "compatible", "自定义", "兼容"),
            urlPlaceholder = true
        ),
        ProviderPreset(
            id = "custom-anthropic",
            name = "Anthropic Compatible (Custom)",
            protocol = Protocol.ANTHROPIC,
            baseUrl = "https://",
            category = PresetCategory.CUSTOM,
            needsKey = false,
            searchAliases = listOf("custom", "anthropic", "claude", "compatible", "自定义", "兼容"),
            urlPlaceholder = true
        ),
        ProviderPreset(
            id = "custom-gemini",
            name = "Gemini Compatible (Custom)",
            protocol = Protocol.GEMINI,
            baseUrl = "https://",
            category = PresetCategory.CUSTOM,
            needsKey = false,
            searchAliases = listOf("custom", "gemini", "google", "compatible", "自定义", "兼容"),
            urlPlaceholder = true
        )
    )

    fun preset(id: String?): ProviderPreset? = presets.firstOrNull { it.id == id }

    fun presetsFor(category: PresetCategory): List<ProviderPreset> = when (category) {
        PresetCategory.RECOMMENDED -> presets.filter { it.recommended }
        else -> presets.filter { it.category == category }
    }

    fun create(config: ProviderConfig): LlmProvider = when (config.protocol) {
        Protocol.OPENAI_CHAT -> OpenAiProvider(responsesApi = false)
        Protocol.OPENAI_RESPONSES -> OpenAiProvider(responsesApi = true)
        Protocol.ANTHROPIC -> AnthropicProvider()
        Protocol.GEMINI -> GeminiProvider()
    }
}
