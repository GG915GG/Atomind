package com.atomind.chat.data.model

import android.content.Context
import android.util.Log
import org.json.JSONObject

/** One model entry from the bundled catalogue (`assets/model_catalog.json`). */
class DsCatalogModel(
    val name: String?,
    val inputs: Set<InputModality>,
    val efforts: List<String>,
    val contextWindow: Int?,
    val maxTokens: Int?,
    val reasoning: Boolean
)

/**
 * Offline catalogue extracted from DeepSeek Harness' built-in per-provider model database
 * (pi-ai provider data files): 1.5k+ models with input modalities, reasoning levels,
 * context windows and output caps. Used when a provider's `/models` endpoint returns ids only.
 */
object DsCatalog {

    private const val TAG = "AtomindCatalog"
    private const val ASSET = "model_catalog.json"

    @Volatile
    private var loaded = false
    private var providers: Map<String, Map<String, DsCatalogModel>> = emptyMap()
    private var global: Map<String, DsCatalogModel> = emptyMap()

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val started = System.currentTimeMillis()
            try {
                val raw = context.assets.open(ASSET).bufferedReader().use { it.readText() }
                val root = JSONObject(raw)
                val g = root.optJSONObject("g")
                val parsedGlobal = HashMap<String, DsCatalogModel>(2048)
                if (g != null) {
                    for (key in g.keys()) {
                        parseEntry(g.optJSONObject(key))?.let { parsedGlobal[key] = it }
                    }
                }
                val p = root.optJSONObject("p")
                val parsedProviders = HashMap<String, Map<String, DsCatalogModel>>()
                if (p != null) {
                    for (pk in p.keys()) {
                        val modelsObj = p.optJSONObject(pk) ?: continue
                        val models = HashMap<String, DsCatalogModel>()
                        for (mk in modelsObj.keys()) {
                            parseEntry(modelsObj.optJSONObject(mk))?.let { models[mk] = it }
                        }
                        parsedProviders[pk] = models
                    }
                }
                providers = parsedProviders
                global = parsedGlobal
                Log.i(TAG, "loaded ${parsedGlobal.size} models / ${parsedProviders.size} providers in ${System.currentTimeMillis() - started}ms")
            } catch (e: Exception) {
                Log.w(TAG, "catalogue load failed", e)
            }
            loaded = true
        }
    }

    private fun parseEntry(obj: JSONObject?): DsCatalogModel? {
        if (obj == null) return null
        val inputs = LinkedHashSet<InputModality>()
        obj.optJSONArray("i")?.let { arr ->
            for (i in 0 until arr.length()) {
                when (arr.optString(i)) {
                    "text" -> inputs += InputModality.TEXT
                    "image" -> inputs += InputModality.IMAGE
                    "audio" -> inputs += InputModality.AUDIO
                    "pdf", "document" -> inputs += InputModality.PDF
                    "video" -> inputs += InputModality.VIDEO
                    else -> inputs += InputModality.FILE
                }
            }
        }
        if (inputs.isEmpty()) inputs += InputModality.TEXT
        val efforts = ArrayList<String>()
        obj.optJSONArray("e")?.let { arr ->
            for (i in 0 until arr.length()) {
                val level = arr.optString(i)
                if (level in Efforts.order) efforts += level
            }
        }
        return DsCatalogModel(
            name = obj.optString("n").takeIf { it.isNotBlank() },
            inputs = inputs,
            efforts = efforts,
            contextWindow = if (obj.has("c")) obj.optInt("c") else null,
            maxTokens = if (obj.has("m")) obj.optInt("m") else null,
            reasoning = obj.optInt("r", 0) == 1
        )
    }

    /** Maps a configured provider to the catalogue's provider bucket. */
    fun providerKey(provider: ProviderConfig): String? {
        val base = provider.baseUrl.lowercase()
        val byHost = when {
            "api.openai.com" in base -> "openai"
            "api.anthropic.com" in base -> "anthropic"
            "generativelanguage.googleapis.com" in base -> "google"
            "api.deepseek.com" in base -> "deepseek"
            "openrouter.ai" in base -> "openrouter"
            "api.x.ai" in base -> "xai"
            "api.mistral.ai" in base -> "mistral"
            "api.groq.com" in base -> "groq"
            "api.together" in base -> "together"
            "fireworks.ai" in base -> "fireworks"
            "api.moonshot" in base -> "moonshotai"
            "bigmodel.cn" in base -> "zai"
            "api.minimax" in base -> "minimax"
            "api.cerebras" in base -> "cerebras"
            "api.nvidia.com" in base -> "nvidia"
            "huggingface.co" in base -> "huggingface"
            "bigmodel" in base -> "zai"
            else -> null
        }
        if (byHost != null) return byHost
        val preset = provider.presetId?.lowercase().orEmpty()
        return when {
            preset.isBlank() -> null
            preset in providers -> preset
            preset == "openai-responses" || preset == "openai" -> "openai"
            else -> null
        }
    }

    /** Provider-scoped lookup: exact id, then id without its vendor prefix. */
    fun find(provider: ProviderConfig, modelId: String): DsCatalogModel? {
        if (!loaded) return null
        val key = providerKey(provider)
        if (key != null) {
            providers[key]?.let { bucket ->
                bucket[modelId]?.let { return it }
                val short = modelId.substringAfterLast('/')
                bucket[short]?.let { return it }
                bucket.entries.firstOrNull { it.key.endsWith("/$short", ignoreCase = true) }?.let { return it.value }
            }
        }
        return findGlobal(modelId)
    }

    fun findGlobal(modelId: String): DsCatalogModel? {
        if (!loaded) return null
        val id = modelId.lowercase()
        global[id]?.let { return it }
        global[id.substringAfterLast('/')]?.let { return it }
        // Loose match: ignore a trailing date / version suffix, e.g. "-0731", "-2025-08-07".
        val trimmed = id.replace(Regex("-(\\d{4}|\\d{8}|\\d{4}-\\d{2}-\\d{2})$"), "")
        if (trimmed != id) {
            global[trimmed]?.let { return it }
            global[trimmed.substringAfterLast('/')]?.let { return it }
        }
        // Fuzzy: "deepseek-flash" -> "deepseek-flash-latest"/"deepseek-flash-2026xx".
        val base = trimmed.substringAfterLast('/')
        return global.entries
            .asSequence()
            .filter { (key, _) ->
                val k = key.substringAfterLast('/')
                k != base && (k.startsWith("$base-") || k.startsWith("$base.") || k == base)
            }
            .minByOrNull { it.key.length }
            ?.value
    }

    val size: Int get() = global.size
}
