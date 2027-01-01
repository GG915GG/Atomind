package com.atomind.chat.data.search

import com.atomind.chat.data.model.AppSettings
import com.atomind.chat.data.provider.ToolSpec
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * DeepSeek's standalone Search / Fetch APIs (`/v1/tools/search`, `/v1/tools/fetch`). They authenticate
 * with the regular API key, so any model in the app can use them through a client-side tool call.
 */
object DeepSeekSearch {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true }

    data class Target(val baseUrl: String, val key: String)

    data class Hit(
        val title: String,
        val url: String,
        val snippet: String,
        val summary: String,
        val content: String,
        val siteName: String?,
        val date: String?,
        val imageUrl: String? = null,
        val imageOriginUrl: String? = null,
        val thumbnailUrl: String? = null,
        val imageAlt: String? = null
    )

    /**
     * Resolves the DeepSeek Search endpoint: the dedicated Search settings win when present, and
     * an empty key/base URL falls back to the first DeepSeek LLM provider that has a key.
     * Returns null when neither route carries a usable credential.
     */
    fun target(settings: AppSettings): Target? {
        val dedicatedKey = settings.searchApiKey.trim()
        val dedicatedBase = settings.searchBaseUrl.trim().trimEnd('/')
        val provider = settings.providers.firstOrNull {
            it.baseUrl.contains("deepseek.com", ignoreCase = true) && it.apiKey.isNotBlank()
        }
        val key = dedicatedKey.ifBlank { provider?.apiKey.orEmpty().trim() }
        if (key.isBlank()) return null
        val base = dedicatedBase.ifBlank { provider?.baseUrl?.trim()?.trimEnd('/').orEmpty() }
            .ifBlank { "https://api.deepseek.com" }
        return Target(base, key)
    }

    private fun endpoint(baseUrl: String, name: String) =
        if (baseUrl.endsWith("/v1")) "$baseUrl/tools/$name" else "$baseUrl/v1/tools/$name"

    suspend fun search(
        target: Target,
        query: String,
        count: Int = 6,
        oriQuestion: String? = null,
        needContent: Boolean = true,
        type: String = TYPE_TEXT,
        imageUrl: String? = null,
        imageBase64: String? = null
    ): List<Hit> = withContext(Dispatchers.IO) {
        val normalizedType = normalizeType(type)
        val hasImageInput = !imageUrl.isNullOrBlank() || !imageBase64.isNullOrBlank()
        val effectiveType = if (normalizedType == TYPE_IMAGE_TO_IMAGE && !hasImageInput) {
            if (query.isNotBlank()) TYPE_TEXT_TO_IMAGE else TYPE_TEXT
        } else {
            normalizedType
        }
        val payload = buildJsonObject {
            put("type", effectiveType)
            if (query.isNotBlank()) put("query", query.take(128))
            put("count", count.coerceIn(1, 50))
            put("need_content", needContent)
            if (!oriQuestion.isNullOrBlank()) put("ori_question", oriQuestion.take(128))
            if (effectiveType == TYPE_IMAGE_TO_IMAGE) {
                put("image", buildJsonObject {
                    when {
                        !imageUrl.isNullOrBlank() -> put("url", imageUrl.trim())
                        !imageBase64.isNullOrBlank() -> put("base64", imageBase64.trim().substringAfter("base64,"))
                    }
                })
            }
        }.toString()
        val request = Request.Builder()
            .url(endpoint(target.baseUrl, "search"))
            .header("Authorization", "Bearer ${target.key}")
            .post(payload.toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Search HTTP ${response.code}: ${body.take(160)}")
            val results = runCatching { json.parseToJsonElement(body).jsonObject["results"] as JsonArray }
                .getOrNull() ?: return@use emptyList()
            results.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val url = obj.str("url") ?: return@mapNotNull null
                val imgObj = obj["image"] as? JsonObject
                val contentText = when (val c = obj["content"]) {
                    is JsonPrimitive -> c.content
                    is JsonArray -> c.mapNotNull { part ->
                        val po = part as? JsonObject ?: return@mapNotNull null
                        when (po.str("type")) {
                            "text" -> po.str("text")
                            "image" -> po.str("img_url")?.let { u ->
                                val alt = po.str("img_alt").orEmpty()
                                if (alt.isNotBlank()) "![${alt}]($u)" else "![]($u)"
                            }
                            else -> null
                        }
                    }.joinToString("\n")
                    else -> ""
                }
                Hit(
                    title = obj.str("title").orEmpty().ifBlank { url },
                    url = url,
                    snippet = obj.str("snippet").orEmpty(),
                    summary = obj.str("summary").orEmpty(),
                    content = contentText,
                    siteName = obj.str("site_name"),
                    date = obj.str("date"),
                    imageUrl = imgObj?.str("url"),
                    imageOriginUrl = imgObj?.str("originurl"),
                    thumbnailUrl = imgObj?.str("thumbnail_url"),
                    imageAlt = imgObj?.str("image_alt")
                )
            }
        }
    }

    suspend fun fetch(target: Target, url: String): String? = withContext(Dispatchers.IO) {
        val payload = buildJsonObject { put("url", url) }.toString()
        val request = Request.Builder()
            .url(endpoint(target.baseUrl, "fetch"))
            .header("Authorization", "Bearer ${target.key}")
            .post(payload.toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body?.string().orEmpty()
            runCatching { json.parseToJsonElement(body).jsonObject.str("content") }.getOrNull()
        }
    }

    /** Compact text handed back to the model as the tool result. */
    fun toolResult(hits: List<Hit>, maxChars: Int = 6000): String {
        if (hits.isEmpty()) return "没有找到相关结果。"
        val builder = StringBuilder()
        hits.forEachIndexed { index, hit ->
            builder.append('[').append(index + 1).append("] ").append(hit.title).append('\n')
            builder.append(hit.url).append('\n')
            val img = hit.imageUrl ?: hit.imageOriginUrl
            if (!img.isNullOrBlank()) {
                builder.append("image_url: ").append(img).append('\n')
                if (!hit.imageOriginUrl.isNullOrBlank() && hit.imageOriginUrl != img) {
                    builder.append("image_origin_url: ").append(hit.imageOriginUrl).append('\n')
                }
                if (!hit.thumbnailUrl.isNullOrBlank()) {
                    builder.append("thumbnail_url: ").append(hit.thumbnailUrl).append('\n')
                }
                if (!hit.imageAlt.isNullOrBlank()) {
                    builder.append("image_alt: ").append(hit.imageAlt).append('\n')
                }
            }
            val body = hit.content.ifBlank { hit.summary.ifBlank { hit.snippet } }
            if (body.isNotBlank()) builder.append(body.take(1200)).append('\n')
            if (hit.date != null) builder.append(hit.date).append('\n')
            builder.append('\n')
            if (builder.length > maxChars) return@forEachIndexed
        }
        return builder.toString().take(maxChars).trim()
    }

    /** Web-frontend-style result text kept as a hidden user turn for later rounds. */
    fun webContext(query: String, hits: List<Hit>): String {
        val builder = StringBuilder("搜索「").append(query).append("」的结果：\n")
        if (hits.isEmpty()) {
            builder.append("（没有结果）")
            return builder.toString()
        }
        hits.take(8).forEachIndexed { index, hit ->
            builder.append(index + 1).append(". ").append(hit.title).append('\n')
            builder.append("   ").append(hit.url).append('\n')
            val body = hit.content.ifBlank { hit.summary.ifBlank { hit.snippet } }
            if (body.isNotBlank()) builder.append("   ").append(body.take(600)).append('\n')
            builder.append('\n')
        }
        return builder.toString().trim()
    }

    /** Citation array compatible with the existing source row (`url_citation`-style). */
    fun citations(hits: List<Hit>): String? {
        if (hits.isEmpty()) return null
        return buildJsonArray {
            hits.take(8).forEach { hit ->
                add(buildJsonObject {
                    put("title", hit.title)
                    put("url", hit.url)
                })
            }
        }.toString()
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

    const val TYPE_TEXT = "text"
    const val TYPE_TEXT_TO_IMAGE = "text_to_image"
    const val TYPE_IMAGE_TO_IMAGE = "image_to_image"

    fun normalizeType(raw: String?): String = when (raw?.trim()?.lowercase()) {
        TYPE_TEXT_TO_IMAGE, "image", "images" -> TYPE_TEXT_TO_IMAGE
        TYPE_IMAGE_TO_IMAGE, "reverse_image" -> TYPE_IMAGE_TO_IMAGE
        else -> TYPE_TEXT
    }

    /** DeepSeek Search API tool schema (supports text, text_to_image, and image_to_image). */
    val specDeepSeek = ToolSpec(
        name = "web_search",
        description = "Search the live web or images and return ranked results (title, url, summary, content, and image URLs for image searches). " +
            "Use it whenever the answer depends on current events, prices, versions, facts, or finding images. " +
            "Supports operators like site:, -site:, \"exact phrase\", lang:zh, after:2025.",
        parametersJson = buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                put("type", buildJsonObject {
                    put("type", "string")
                    put("enum", buildJsonArray {
                        add(JsonPrimitive(TYPE_TEXT))
                        add(JsonPrimitive(TYPE_TEXT_TO_IMAGE))
                        add(JsonPrimitive(TYPE_IMAGE_TO_IMAGE))
                    })
                    put("description", "Search mode: 'text' (default, web pages), 'text_to_image' (find images by text query), or 'image_to_image' (reverse image search using image_url).")
                })
                put("query", buildJsonObject {
                    put("type", "string")
                    put("description", "Search query, 1-128 characters. Required for 'text' and 'text_to_image', optional for 'image_to_image'.")
                })
                put("count", buildJsonObject {
                    put("type", "integer")
                    put("description", "How many results to return (1-50, default 6).")
                })
                put("need_content", buildJsonObject {
                    put("type", "boolean")
                    put("description", "Fetch page content for the top results (slower, bigger).")
                })
                put("image_url", buildJsonObject {
                    put("type", "string")
                    put("description", "Public HTTP/HTTPS image URL for 'image_to_image' mode only.")
                })
            })
            put("required", buildJsonArray { add(JsonPrimitive("query")) })
        }.toString()
    )

    /** Standard text-only web_search schema for Bing / Tavily / Serper / Brave / Exa / Bocha / Zhipu / Jina / SearXNG / Custom. */
    val specTextOnly = ToolSpec(
        name = "web_search",
        description = "Search the live web for text results (title, url, snippet). Use it for current events, facts, prices, or documentation. Does NOT support image search (text_to_image/image_to_image).",
        parametersJson = buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                put("query", buildJsonObject {
                    put("type", "string")
                    put("description", "Search query, 1-128 characters.")
                })
                put("count", buildJsonObject {
                    put("type", "integer")
                    put("description", "How many results to return (1-20, default 6).")
                })
            })
            put("required", buildJsonArray { add(JsonPrimitive("query")) })
        }.toString()
    )

    /** Kept as default alias pointing to the DeepSeek schema for callers referencing DeepSeekSearch.spec. */
    val spec: ToolSpec = specDeepSeek

    fun specForRoute(route: String): ToolSpec = when (route.trim().lowercase()) {
        "deepseek" -> specDeepSeek
        else -> specTextOnly
    }

    fun routeCapabilitySummary(route: String): String = when (route.trim().lowercase()) {
        "deepseek" -> "DeepSeek Search（支持 text 网页搜索、text_to_image 以文搜图、image_to_image 以图搜图、need_content 正文抓取）"
        "bing_free" -> "Bing 免费搜索（仅支持 text 网页搜索，不支持图片搜索 text_to_image/image_to_image）"
        "tavily" -> "Tavily Search（仅支持 text 网页搜索，不支持图片搜索）"
        "serper" -> "Serper / Google Search（仅支持 text 网页搜索，不支持图片搜索）"
        "brave" -> "Brave Search（仅支持 text 网页搜索，不支持图片搜索）"
        "exa" -> "Exa Neural Search（仅支持 text 语义搜索，不支持图片搜索）"
        "bocha" -> "博查 Bocha Search（仅支持 text 网页搜索，不支持图片搜索）"
        "zhipu" -> "智谱 Web Search（仅支持 text 网页搜索，不支持图片搜索）"
        "jina" -> "Jina Search（仅支持 text 网页搜索，不支持图片搜索）"
        "searxng" -> "SearXNG 自托管搜索（仅支持 text 网页搜索，不支持图片搜索）"
        "custom" -> "自定义通用搜索 API（仅支持 text 网页搜索，不支持图片搜索）"
        else -> "$route（仅支持 text 网页搜索）"
    }

    fun parseCount(arguments: org.json.JSONObject): Int =
        arguments.optInt("count", 6).coerceIn(1, 50)

    fun parseNeedContent(arguments: org.json.JSONObject): Boolean =
        if (arguments.has("need_content")) arguments.optBoolean("need_content", true) else true

    fun parseType(arguments: org.json.JSONObject): String =
        normalizeType(arguments.optString("type").takeIf { it.isNotBlank() })

    fun parseImageUrl(arguments: org.json.JSONObject): String? =
        arguments.optString("image_url").trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }
}
