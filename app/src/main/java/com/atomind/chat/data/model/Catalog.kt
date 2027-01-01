package com.atomind.chat.data.model

/**
 * Built-in capability knowledge base.
 *
 * Provider model-list endpoints mostly return ids only (OpenAI / Anthropic / Gemini), while a few
 * gateways (OpenRouter, vLLM, LM Studio) return rich capability metadata. [CapabilityResolver]
 * merges both: remote metadata wins, this catalogue fills the gaps, and a protocol-flavoured
 * fallback covers models we have never seen.
 */
object ModelCatalog {

    data class Rule(
        val pattern: Regex,
        val inputs: Set<InputModality>,
        val efforts: List<String>,
        val contextWindow: Int? = null,
        val reasoningStream: Boolean = false,
        val tools: Boolean = true
    )

    private fun r(
        regex: String,
        inputs: Set<InputModality>,
        efforts: List<String> = emptyList(),
        ctx: Int? = null,
        reasoningStream: Boolean = false
    ) = Rule(Regex(regex, RegexOption.IGNORE_CASE), inputs, efforts, ctx, reasoningStream)

    private val T = setOf(InputModality.TEXT)
    private val TI = setOf(InputModality.TEXT, InputModality.IMAGE)
    private val TIP = setOf(InputModality.TEXT, InputModality.IMAGE, InputModality.PDF)
    private val TIPV = setOf(InputModality.TEXT, InputModality.IMAGE, InputModality.PDF, InputModality.VIDEO)
    private val TIA = setOf(InputModality.TEXT, InputModality.IMAGE, InputModality.AUDIO)
    private val TF = setOf(InputModality.TEXT, InputModality.FILE)
    private val TIF = setOf(InputModality.TEXT, InputModality.IMAGE, InputModality.FILE)

    /** Ordered: the first match wins, so put the most specific patterns first. */
    private val rules: List<Rule> = listOf(
        // ---- OpenAI ----
        r("^gpt-5\\.1", TI, Efforts.openAiEfforts + Efforts.NONE, 400_000, true),
        r("^gpt-5", TI, Efforts.openAiEfforts, 400_000, true),
        r("^gpt-4\\.1", TI, listOf(Efforts.NONE), 1_048_576),
        r("^gpt-4o-audio", TIA, listOf(Efforts.NONE), 128_000),
        r("^gpt-4o-(realtime|transcribe)", TIA, emptyList(), 128_000),
        r("^gpt-4o", TI, listOf(Efforts.NONE), 128_000),
        r("^chatgpt-4o", TI, listOf(Efforts.NONE), 128_000),
        r("^o1-preview", T, Efforts.openAiLegacyEfforts, 128_000, true),
        r("^o1", TI, Efforts.openAiLegacyEfforts, 200_000, true),
        r("^o3", TI, Efforts.openAiLegacyEfforts, 200_000, true),
        r("^o4", TI, Efforts.openAiLegacyEfforts, 200_000, true),
        r("^gpt-4-turbo", TI, emptyList(), 128_000),
        r("^gpt-4-vision", TI, emptyList(), 128_000),
        r("^gpt-4", T, emptyList(), 8_192),
        r("^gpt-3\\.5", T, emptyList(), 16_385),

        // ---- Anthropic ----
        r("^claude-.*-(opus|sonnet)-4", TIP, Efforts.anthropicEfforts, 1_000_000, true),
        r("^claude-3-7-sonnet", TIP, Efforts.anthropicEfforts, 200_000, true),
        r("^claude-(opus|sonnet)-4", TIP, Efforts.anthropicEfforts, 200_000, true),
        r("^claude-3-5-(sonnet|haiku)", TIP, listOf(Efforts.NONE), 200_000),
        r("^claude-3-(opus|sonnet)", TI, listOf(Efforts.NONE), 200_000),
        r("^claude-3-haiku", TI, listOf(Efforts.NONE), 200_000),
        r("^claude", TIP, Efforts.anthropicEfforts, 200_000, true),

        // ---- Google Gemini ----
        r("^gemini-3", TIPV + InputModality.AUDIO, Efforts.geminiLevels, 1_000_000, true),
        r("^gemini-2\\.5-(pro|flash)", TIPV + InputModality.AUDIO, Efforts.geminiBudgets, 1_048_576, true),
        r("^gemini-2\\.0-flash", TIPV + InputModality.AUDIO, listOf(Efforts.NONE), 1_048_576),
        r("^gemini-1\\.5", TIPV + InputModality.AUDIO, listOf(Efforts.NONE), 2_097_152),
        r("^gemini", TIPV, listOf(Efforts.NONE), 1_048_576),

        // ---- DeepSeek ----
        r("^deepseek-(reasoner|r1)", T, listOf(Efforts.NONE), 131_072, true),
        r("^deepseek", T, listOf(Efforts.NONE), 131_072),

        // ---- Qwen / Alibaba ----
        r("qwen.*omni|qwen2?-?audio", TIA, emptyList(), 131_072),
        r("qwen.*vl|qwen.*vision", TI, emptyList(), 131_072),
        r("^qwen", T, emptyList(), 131_072),

        // ---- Moonshot / Kimi ----
        r("kimi.*(k2|thinking)|^kimi-k2", TI, listOf(Efforts.NONE), 262_144, true),
        r("^moonshot|^kimi", T, emptyList(), 131_072),

        // ---- Zhipu GLM ----
        r("^glm-4\\.5v|^glm-4v", TI, listOf(Efforts.NONE), 131_072),
        r("^glm", T, listOf(Efforts.NONE), 131_072),

        // ---- xAI ----
        r("^grok-4", TI, listOf(Efforts.LOW, Efforts.MEDIUM, Efforts.HIGH), 256_000, true),
        r("^grok", TI, emptyList(), 131_072),

        // ---- Mistral ----
        r("^pixtral|magistral", TI, listOf(Efforts.NONE), 131_072),
        r("^mistral", T, emptyList(), 131_072),

        // ---- Meta / local ----
        r("^llama-?4", TI, listOf(Efforts.NONE), 131_072),
        r("^llama", T, emptyList(), 131_072),
        r("^gemma", T, emptyList(), 131_072)
    )

    val hiddenPrefixes = listOf("whisper", "tts-", "text-embedding", "dall-e", "omni-moderation")

    fun isHidden(modelId: String): Boolean {
        val lower = modelId.lowercase()
        return hiddenPrefixes.any { lower.startsWith(it) || lower.contains("/$it") }
    }

    fun lookup(modelId: String): Rule? {
        val id = modelId.substringAfterLast('/')
        return rules.firstOrNull { it.pattern.containsMatchIn(id) }
    }

    fun fallbackFor(protocol: Protocol): Rule = when (protocol) {
        Protocol.ANTHROPIC -> Rule(Regex(".*"), TIP, Efforts.anthropicEfforts, 200_000)
        Protocol.GEMINI -> Rule(Regex(".*"), TIPV + InputModality.AUDIO, Efforts.geminiLevels, 1_000_000)
        // Unknown OpenAI-compatible models: let the user try every input kind and every
        // reasoning level instead of silently hiding the controls (providers rarely advertise).
        Protocol.OPENAI_CHAT, Protocol.OPENAI_RESPONSES ->
            Rule(Regex(".*"), setOf(
                InputModality.TEXT, InputModality.IMAGE, InputModality.AUDIO,
                InputModality.PDF, InputModality.FILE
            ), Efforts.openAiEfforts, null)
    }
}

/** Remote metadata a provider may expose for one model. Missing values fall through to the catalogue. */
data class RemoteModelMeta(
    val id: String,
    val displayName: String? = null,
    val inputModalities: Set<InputModality>? = null,
    val supportedParameters: Set<String>? = null,
    val contextWindow: Int? = null,
    val description: String? = null,
    val maxOutputTokens: Int? = null
)

/** Pseudo effort id: llama.cpp / Qwen turns thinking on through the chat template. */
const val QWEN_ON: String = "on"

object CapabilityResolver {

    /** llama.cpp / Ollama / LM Studio / emulator host, including the common local ports. */
    private fun isLocalModelEndpoint(baseUrl: String): Boolean {
        val u = baseUrl.lowercase()
        return u.contains("127.0.0.1") || u.contains("localhost") ||
            u.contains("10.0.2.2") || u.contains(":8090") || u.contains(":8080") ||
            u.contains(":11434") || u.contains(":1234")
    }

    fun resolve(
        provider: ProviderConfig,
        remote: RemoteModelMeta
    ): ModelInfo {
        val known = ModelCatalog.lookup(remote.id)
        val catalog = DsCatalog.find(provider, remote.id)
        val fallback = ModelCatalog.fallbackFor(provider.protocol)

        // The bundled DSH catalogue is authoritative: it carries the exact inputs and thinking
        // levels each model accepts, while /models metadata is inconsistent across gateways.
        val catalogInputs = catalog?.inputs
            ?: remote.inputModalities
            ?: known?.inputs
            ?: fallback.inputs
        // llama.cpp is the one local endpoint whose /models usually advertises text only; the
        // model may still have a vision projector (mmproj) loaded. Let the user try images there
        // instead of hiding the gallery button because the id is "Qwen…" (the catalogue matches
        // those to text-only). The server rejects the request if no mmproj is loaded.
        // User-added / default OpenAI-compatible models are treated as multimodal unless the
        // endpoint itself rejects images. Images are serialized as OpenAI vision content parts
        // (`image_url` with a data URL); keeping this explicit avoids a text-only fallback hiding
        // the gallery button for a custom model id the catalog does not know.
        val defaultVision = provider.protocol == Protocol.OPENAI_CHAT ||
            provider.protocol == Protocol.OPENAI_RESPONSES
        val isGeminiProtocol = provider.protocol == Protocol.GEMINI
        val isTextOnlyEmbedding = ModelCatalog.isHidden(remote.id) ||
            remote.id.contains("embed", ignoreCase = true) ||
            remote.id.contains("tts", ignoreCase = true) ||
            remote.id.contains("whisper", ignoreCase = true)
        val geminiInputs = if (isGeminiProtocol && !isTextOnlyEmbedding) {
            catalogInputs + InputModality.VIDEO + InputModality.AUDIO
        } else {
            catalogInputs
        }
        val inputs = if (
            (isLocalModelEndpoint(provider.baseUrl) && provider.protocol == Protocol.OPENAI_CHAT) ||
            defaultVision
        ) {
            catalogInputs + InputModality.IMAGE
        } else {
            geminiInputs
        }

        val efforts = when {
            catalog != null && catalog.efforts.isNotEmpty() -> catalog.efforts
            remote.supportedParameters != null -> effortsFromParameters(remote.supportedParameters, provider.protocol)
            known != null -> known.efforts
            else -> fallback.efforts
        }

        // Two corrections on top of the catalogue:
        //  * a reasoning model can always be told to stop thinking (DeepSeek: thinking.disabled,
        //    OpenAI-compatible gateways: reasoning.enabled=false), so "off" must be selectable —
        //    otherwise the stored "none" fails the `efforts.contains` check and is silently dropped,
        //    which reads as "off looks like default".
        //  * DeepSeek serves low/high/max for v4 but the catalogue only lists high/max for pro;
        //    low is valid there, so expose the full ladder.
        // llama.cpp / Qwen only expose on/off through the chat template, so present exactly those
        // two choices instead of an empty ladder or a bogus effort scale.
        val qwenStyle = remote.id.contains("qwen", ignoreCase = true) ||
            provider.baseUrl.contains("127.0.0.1") || provider.baseUrl.contains("localhost")
        if (qwenStyle) {
            return ModelInfo(
                providerId = provider.id,
                id = remote.id,
                displayName = remote.displayName?.takeIf { it.isNotBlank() } ?: remote.id,
                inputs = inputs,
                efforts = listOf(Efforts.NONE, QWEN_ON),
                source = if (catalog != null) ModelSource.KNOWN else ModelSource.FALLBACK,
                contextWindow = catalog?.contextWindow ?: remote.contextWindow ?: known?.contextWindow,
                supportsTools = true,
                supportsReasoningStream = true,
                maxOutputTokens = remote.maxOutputTokens ?: catalog?.maxTokens
            )
        }
        val resolved = Efforts.sort(efforts).toMutableList()
        if (resolved.isNotEmpty() && Efforts.NONE !in resolved) resolved.add(0, Efforts.NONE)
        if (provider.baseUrl.contains("deepseek.com", ignoreCase = true) &&
            resolved.any { it == Efforts.LOW || it == Efforts.HIGH || it == Efforts.MAX }
        ) {
            resolved.clear()
            resolved.addAll(listOf(Efforts.NONE, Efforts.LOW, Efforts.HIGH, Efforts.MAX))
        }

        return ModelInfo(
            providerId = provider.id,
            id = remote.id,
            displayName = remote.displayName?.takeIf { it.isNotBlank() } ?: remote.id,
            inputs = inputs,
            efforts = Efforts.sort(resolved),
            source = when {
                catalog != null && (catalog.inputs.isNotEmpty() || catalog.efforts.isNotEmpty()) -> ModelSource.KNOWN
                remote.inputModalities != null || remote.supportedParameters != null -> ModelSource.REMOTE
                known != null -> ModelSource.KNOWN
                else -> ModelSource.FALLBACK
            },
            contextWindow = remote.contextWindow ?: catalog?.contextWindow
                ?: known?.contextWindow ?: fallback.contextWindow,
            description = remote.description,
            supportsReasoningStream = catalog?.reasoning == true || known?.reasoningStream == true,
            supportsTools = remote.supportedParameters?.contains("tools") ?: (known?.tools ?: true),
            maxOutputTokens = remote.maxOutputTokens ?: catalog?.maxTokens
        )
    }

    private fun effortsFromParameters(params: Set<String>, protocol: Protocol): List<String> {
        val reasoning = params.contains("reasoning") || params.contains("include_reasoning")
        val effortParam = params.any { it == "reasoning_effort" || it == "reasoning.effort" || it == "effort" }
        return when {
            effortParam && protocol == Protocol.ANTHROPIC -> Efforts.anthropicEfforts
            effortParam && protocol == Protocol.GEMINI -> Efforts.geminiLevels
            effortParam -> Efforts.openAiEfforts
            reasoning -> listOf(Efforts.NONE)
            else -> emptyList()
        }
    }
}

/** Last-resort catalogue used when /models is unreachable, so the app never dead-ends. */
fun CapabilityResolver.fallbackModels(provider: ProviderConfig): List<ModelInfo> {
    val host = runCatching { java.net.URI(provider.baseUrl).host.orEmpty() }.getOrDefault("").lowercase()
    val ids = when {
        host.contains("deepseek.com") -> listOf(
            "deepseek-v4-pro", "deepseek-flash", "deepseek-reasoner", "deepseek-chat"
        )
        host.contains("openai.com") -> listOf(
            "gpt-4o", "gpt-4o-mini", "gpt-4.1", "gpt-4.1-mini", "o3", "o3-mini", "o4-mini"
        )
        host.contains("anthropic.com") -> listOf(
            "claude-sonnet-4-5", "claude-opus-4-5", "claude-haiku-4-5", "claude-3-7-sonnet-latest"
        )
        host.contains("googleapis.com") -> listOf(
            "gemini-2.5-pro", "gemini-2.5-flash", "gemini-2.5-flash-lite",
            "gemini-3-pro-preview", "gemini-3.1-flash-lite", "gemini-flash-lite-latest"
        )
        host.contains("openrouter.ai") -> listOf(
            "openai/gpt-4o-mini", "anthropic/claude-3.7-sonnet",
            "google/gemini-2.5-flash", "deepseek/deepseek-chat"
        )
        host.contains("groq.com") -> listOf(
            "llama-3.3-70b-versatile", "llama-3.1-8b-instant", "mixtral-8x7b-32768"
        )
        host.contains("x.ai") -> listOf(
            "grok-4", "grok-3", "grok-3-mini"
        )
        host.contains("mistral.ai") -> listOf(
            "mistral-large-latest", "mistral-medium-latest", "magistral-medium-latest"
        )
        host.contains("perplexity.ai") -> listOf(
            "sonar-pro", "sonar", "sonar-reasoning-pro"
        )
        host.contains("cohere.com") -> listOf(
            "command-a-03-2025", "command-r-plus-08-2024", "command-r-08-2024"
        )
        host.contains("together.xyz") -> listOf(
            "meta-llama/Llama-3.3-70B-Instruct-Turbo", "deepseek-ai/DeepSeek-V3"
        )
        host.contains("fireworks.ai") -> listOf(
            "accounts/fireworks/models/llama-v3p3-70b-instruct", "accounts/fireworks/models/deepseek-v3"
        )
        host.contains("nvidia.com") -> listOf(
            "nvidia/llama-3.1-nemotron-70b-instruct", "meta/llama-3.3-70b-instruct"
        )
        host.contains("huggingface.co") -> listOf(
            "meta-llama/Llama-3.3-70B-Instruct", "Qwen/Qwen2.5-72B-Instruct"
        )
        host.contains("vercel.sh") -> listOf(
            "openai/gpt-4o-mini", "anthropic/claude-sonnet-4"
        )
        host.contains("cerebras.ai") -> listOf(
            "llama-3.3-70b", "qwen-3-32b"
        )
        host.contains("dashscope.aliyuncs.com") -> listOf(
            "qwen-plus", "qwen-max", "qwen3-235b-a22b"
        )
        host.contains("siliconflow.cn") -> listOf(
            "deepseek-ai/DeepSeek-V3", "deepseek-ai/DeepSeek-R1", "Qwen/Qwen3-32B"
        )
        host.contains("moonshot.cn") -> listOf(
            "kimi-k2-0905-preview", "moonshot-v1-128k"
        )
        host.contains("bigmodel.cn") -> listOf(
            "glm-4.5", "glm-4.5-air", "glm-4-plus"
        )
        host.contains("volces.com") -> listOf(
            "doubao-1-5-pro-32k-250115", "deepseek-v3-250324"
        )
        host.contains("minimax.chat") -> listOf(
            "MiniMax-Text-01", "abab6.5s-chat"
        )
        host.contains("lingyiwanwu.com") -> listOf(
            "yi-lightning", "yi-large"
        )
        host.contains("baichuan-ai.com") -> listOf(
            "Baichuan4-Turbo", "Baichuan4"
        )
        host.contains("stepfun.com") -> listOf(
            "step-2-16k", "step-1-flash"
        )
        host.contains("xf-yun.com") -> listOf(
            "4.0Ultra", "generalv3.5", "lite"
        )
        host.contains("hunyuan.cloud.tencent.com") -> listOf(
            "hunyuan-turbos-latest", "hunyuan-t1-latest"
        )
        host.contains("qianfan.baidubce.com") -> listOf(
            "ernie-4.5-8k-preview", "deepseek-v3"
        )
        host.contains("modelscope.cn") -> listOf(
            "Qwen/Qwen3-235B-A22B", "deepseek-ai/DeepSeek-V3"
        )
        host.contains("infini-ai.com") -> listOf(
            "deepseek-v3", "deepseek-r1"
        )
        host.contains("localhost") || host.contains("127.0.0.1") -> listOf(
            "Qwen3.6-35B-A3B-heretic", "local-model"
        )
        else -> when (provider.protocol) {
            Protocol.OPENAI_CHAT -> listOf("gpt-4o", "gpt-4o-mini", "gpt-4.1", "o3-mini")
            Protocol.OPENAI_RESPONSES -> listOf("gpt-5.1", "gpt-5", "gpt-4.1", "o3")
            Protocol.ANTHROPIC -> listOf("claude-sonnet-4-5", "claude-opus-4-5", "claude-3-7-sonnet-latest")
            Protocol.GEMINI -> listOf("gemini-2.5-pro", "gemini-2.5-flash", "gemini-3-pro-preview")
        }
    }
    return ids.map { id -> resolve(provider, RemoteModelMeta(id = id)) }
}
