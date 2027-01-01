package com.atomind.chat.data.search

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Multi-provider web search client. Every route speaks its own protocol but returns the same
 * [DeepSeekSearch.Hit] list shape the DeepSeek / Bing-free routes produce, so the chat tool loop,
 * citations and settings pages work unchanged.
 *
 * Supported routes: bocha, tavily, serper, brave, exa, zhipu, jina, searxng, custom.
 * Failures (non-2xx HTTP, malformed JSON, missing result arrays, provider error payloads) throw
 * [IllegalStateException] with a readable Chinese message so the caller can show the real cause.
 */
object MultiSearchClient {

    private const val DEFAULT_BOCHA = "https://api.bochaai.com/v1/web-search"
    private const val DEFAULT_TAVILY = "https://api.tavily.com/search"
    private const val DEFAULT_SERPER = "https://google.serper.dev/search"
    private const val DEFAULT_BRAVE = "https://api.search.brave.com/res/v1/web/search"
    private const val DEFAULT_EXA = "https://api.exa.ai/search"
    private const val DEFAULT_ZHIPU = "https://open.bigmodel.cn/api/paas/v4/web_search"
    private const val DEFAULT_JINA = "https://s.jina.ai/"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Runs a search on [route] with the given endpoint [baseUrl] (blank = provider default) and
     * [apiKey] (blank is rejected except for searxng, where the Bearer header is optional).
     * Returns at most [count] hits.
     */
    suspend fun search(
        route: String,
        baseUrl: String,
        apiKey: String,
        query: String,
        count: Int = 10
    ): List<DeepSeekSearch.Hit> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) throw IllegalStateException("搜索关键词不能为空")
        val limit = count.coerceIn(1, 20)
        val key = apiKey.trim()
        val base = baseUrl.trim()
        when (route.trim().lowercase()) {
            "bocha" -> searchBocha(base, requireKey(key, "博查 Bocha"), q, limit)
            "tavily" -> searchTavily(base, requireKey(key, "Tavily"), q, limit)
            "serper" -> searchSerper(base, requireKey(key, "Serper"), q, limit)
            "brave" -> searchBrave(base, requireKey(key, "Brave Search"), q, limit)
            "exa" -> searchExa(base, requireKey(key, "Exa"), q, limit)
            "zhipu" -> searchZhipu(base, requireKey(key, "智谱 Web Search"), q, limit)
            "jina" -> searchJina(base, requireKey(key, "Jina Search"), q, limit)
            "searxng" -> searchSearxng(base, key, q, limit)
            "custom" -> searchCustom(base, key, q, limit)
            else -> throw IllegalStateException("不支持的搜索协议：${route.trim()}")
        }
    }

    /**
     * Generic custom search API adapter:
     * - Supports URL templates containing `{query}` / `{count}` (GET).
     * - Otherwise tries POST JSON `{query, q, count}` first, falling back to GET `?q=...&count=...`.
     * - Extracts hits from common JSON array paths (`results`, `data`, `items`, `webPages.value`, `organic`, `web.results`).
     */
    private fun searchCustom(base: String, key: String, query: String, limit: Int): List<DeepSeekSearch.Hit> {
        val rawUrl = base.trim()
        if (rawUrl.isBlank()) throw IllegalStateException("自定义搜索 API 地址不能为空")
        val headers = if (key.isNotBlank()) mapOf("Authorization" to "Bearer $key") else emptyMap()
        if (rawUrl.contains("{query}")) {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8")
            val targetUrl = rawUrl.replace("{query}", encoded).replace("{count}", limit.toString())
            val reqBuilder = Request.Builder().url(targetUrl).get()
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            val body = executeText("自定义搜索", reqBuilder.build())
            return parseGenericResponse(body, limit)
        }
        val payload = buildJsonObject {
            put("query", query)
            put("q", query)
            put("count", limit)
        }.toString()
        val postResult = runCatching {
            val root = postJson("自定义搜索", rawUrl, payload, headers)
            extractGenericHits(root, limit)
        }
        if (postResult.isSuccess && postResult.getOrNull()?.isNotEmpty() == true) {
            return postResult.getOrThrow()
        }
        val httpUrl = rawUrl.toHttpUrlOrNull()
            ?: throw postResult.exceptionOrNull() ?: IllegalStateException("自定义搜索 API 地址无效：$rawUrl")
        val getUrl = httpUrl.newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("query", query)
            .addQueryParameter("count", limit.toString())
            .build()
        val getBuilder = Request.Builder().url(getUrl).get()
        headers.forEach { (k, v) -> getBuilder.header(k, v) }
        val getBody = executeText("自定义搜索", getBuilder.build())
        val getHits = parseGenericResponse(getBody, limit)
        if (getHits.isNotEmpty()) return getHits
        postResult.exceptionOrNull()?.let { throw it }
        return emptyList()
    }

    private fun executeText(label: String, request: Request): String {
        return try {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("$label HTTP ${resp.code}：${body.take(160)}")
                body
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException("$label 网络错误：${e.message ?: e.javaClass.simpleName}", e)
        }
    }

    private fun parseGenericResponse(body: String, limit: Int): List<DeepSeekSearch.Hit> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        val el = runCatching { json.parseToJsonElement(trimmed) }.getOrNull()
        return when (el) {
            is JsonObject -> extractGenericHits(el, limit)
            is JsonArray -> mapGenericArray(el, limit)
            else -> listOf(
                DeepSeekSearch.Hit(
                    title = "Search Result",
                    url = "",
                    snippet = trimmed.take(1200),
                    summary = trimmed.take(1200),
                    content = trimmed.take(4000),
                    siteName = null,
                    date = null
                )
            )
        }
    }

    private fun extractGenericHits(root: JsonObject, limit: Int): List<DeepSeekSearch.Hit> {
        val candidateArrays = listOfNotNull(
            root["results"] as? JsonArray,
            root["items"] as? JsonArray,
            root["organic"] as? JsonArray,
            root["data"] as? JsonArray,
            ((root["data"] as? JsonObject)?.get("results") as? JsonArray),
            (((root["data"] as? JsonObject)?.get("webPages") as? JsonObject)?.get("value") as? JsonArray),
            ((root["web"] as? JsonObject)?.get("results") as? JsonArray),
            ((root["search_result"] as? JsonArray))
        )
        val arr = candidateArrays.firstOrNull { it.isNotEmpty() } ?: return emptyList()
        return mapGenericArray(arr, limit)
    }

    private fun mapGenericArray(items: JsonArray, limit: Int): List<DeepSeekSearch.Hit> {
        return items.take(limit).mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val link = str(obj, "url") ?: str(obj, "link") ?: str(obj, "href") ?: ""
            val title = str(obj, "title") ?: str(obj, "name") ?: link
            val snippet = str(obj, "snippet") ?: str(obj, "description") ?: str(obj, "summary") ?: str(obj, "content") ?: ""
            if (title.isBlank() && link.isBlank() && snippet.isBlank()) return@mapNotNull null
            val imgObj = obj["image"] as? JsonObject
            val imageUrl = imgObj?.let { str(it, "url") ?: str(it, "originurl") } ?: str(obj, "image_url") ?: str(obj, "thumbnail")
            DeepSeekSearch.Hit(
                title = title.ifBlank { link },
                url = link,
                snippet = snippet,
                summary = snippet,
                content = str(obj, "content").orEmpty(),
                siteName = str(obj, "site_name") ?: str(obj, "source"),
                date = str(obj, "date") ?: str(obj, "publishedDate"),
                imageUrl = imageUrl,
                thumbnailUrl = imgObj?.let { str(it, "thumbnail_url") }
            )
        }
    }

    // ---------------------------------------------------------------- providers

    private fun searchBocha(base: String, key: String, query: String, limit: Int): List<DeepSeekSearch.Hit> {
        val url = base.ifBlank { DEFAULT_BOCHA }
        val payload = buildJsonObject {
            put("query", query)
            put("count", limit)
            put("summary", true)
            put("freshness", "noLimit")
        }.toString()
        val root = postJson("博查 Bocha", url, payload, mapOf("Authorization" to "Bearer $key"))
        val code = primitiveText(root["code"])
        if (code != "200") {
            val msg = str(root, "msg") ?: str(root, "message") ?: "未知错误"
            throw IllegalStateException("博查 Bocha 接口返回错误（code=${code ?: "缺失"}）：$msg")
        }
        val items = arrayAt("博查 Bocha", root, listOf("data", "webPages", "value"))
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val link = str(obj, "url") ?: return@mapNotNull null
            val summary = str(obj, "summary").orEmpty()
            val snippet = str(obj, "snippet").orEmpty()
            DeepSeekSearch.Hit(
                title = str(obj, "name") ?: link,
                url = link,
                snippet = snippet,
                summary = summary,
                content = summary.ifBlank { snippet },
                siteName = str(obj, "siteName"),
                date = str(obj, "datePublished")
            )
        }.take(limit)
    }

    private fun searchTavily(base: String, key: String, query: String, limit: Int): List<DeepSeekSearch.Hit> {
        val url = base.ifBlank { DEFAULT_TAVILY }
        val payload = buildJsonObject {
            put("query", query)
            put("max_results", limit)
            put("search_depth", "basic")
        }.toString()
        val root = postJson("Tavily", url, payload, mapOf("Authorization" to "Bearer $key"))
        val items = arrayAt("Tavily", root, listOf("results"))
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val link = str(obj, "url") ?: return@mapNotNull null
            val content = str(obj, "content").orEmpty()
            DeepSeekSearch.Hit(
                title = str(obj, "title") ?: link,
                url = link,
                snippet = content,
                summary = content,
                content = content,
                siteName = null,
                date = str(obj, "published_date")
            )
        }.take(limit)
    }

    private fun searchSerper(base: String, key: String, query: String, limit: Int): List<DeepSeekSearch.Hit> {
        val url = base.ifBlank { DEFAULT_SERPER }
        val payload = buildJsonObject {
            put("q", query)
            put("num", limit)
        }.toString()
        val root = postJson("Serper", url, payload, mapOf("X-API-KEY" to key))
        val items = arrayAt("Serper", root, listOf("organic"))
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val link = str(obj, "link") ?: return@mapNotNull null
            val snippet = str(obj, "snippet").orEmpty()
            DeepSeekSearch.Hit(
                title = str(obj, "title") ?: link,
                url = link,
                snippet = snippet,
                summary = snippet,
                content = snippet,
                siteName = null,
                date = str(obj, "date")
            )
        }.take(limit)
    }

    private fun searchBrave(base: String, key: String, query: String, limit: Int): List<DeepSeekSearch.Hit> {
        val url = buildUrl(
            "Brave Search",
            base.ifBlank { DEFAULT_BRAVE },
            "",
            listOf("q" to query, "count" to limit.toString())
        )
        val root = getJson("Brave Search", url, mapOf("X-Subscription-Token" to key))
        val items = arrayAt("Brave Search", root, listOf("web", "results"))
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val link = str(obj, "url") ?: return@mapNotNull null
            val description = str(obj, "description").orEmpty()
            DeepSeekSearch.Hit(
                title = str(obj, "title") ?: link,
                url = link,
                snippet = description,
                summary = description,
                content = description,
                siteName = null,
                date = str(obj, "page_age")
            )
        }.take(limit)
    }

    private fun searchExa(base: String, key: String, query: String, limit: Int): List<DeepSeekSearch.Hit> {
        val url = base.ifBlank { DEFAULT_EXA }
        val payload = buildJsonObject {
            put("query", query)
            put("numResults", limit)
            put("type", "auto")
            put("contents", buildJsonObject { put("text", true) })
        }.toString()
        val root = postJson("Exa", url, payload, mapOf("x-api-key" to key))
        val items = arrayAt("Exa", root, listOf("results"))
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val link = str(obj, "url") ?: return@mapNotNull null
            val text = str(obj, "text").orEmpty()
            DeepSeekSearch.Hit(
                title = str(obj, "title") ?: link,
                url = link,
                snippet = text.take(500),
                summary = text.take(500),
                content = text,
                siteName = null,
                date = str(obj, "publishedDate")
            )
        }.take(limit)
    }

    private fun searchZhipu(base: String, key: String, query: String, limit: Int): List<DeepSeekSearch.Hit> {
        val url = base.ifBlank { DEFAULT_ZHIPU }
        val payload = buildJsonObject {
            put("search_query", query)
            put("search_engine", "search_std")
            put("count", limit)
        }.toString()
        val root = postJson("智谱 Web Search", url, payload, mapOf("Authorization" to "Bearer $key"))
        val items = arrayAt("智谱 Web Search", root, listOf("search_result"))
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val link = str(obj, "link") ?: return@mapNotNull null
            val content = str(obj, "content").orEmpty()
            DeepSeekSearch.Hit(
                title = str(obj, "title") ?: link,
                url = link,
                snippet = content,
                summary = content,
                content = content,
                siteName = str(obj, "media"),
                date = str(obj, "publish_date")
            )
        }.take(limit)
    }

    private fun searchJina(base: String, key: String, query: String, limit: Int): List<DeepSeekSearch.Hit> {
        val url = buildUrl(
            "Jina Search",
            base.ifBlank { DEFAULT_JINA },
            "",
            listOf("q" to query)
        )
        val root = getJson(
            "Jina Search",
            url,
            mapOf("Authorization" to "Bearer $key", "Accept" to "application/json")
        )
        val items = arrayAt("Jina Search", root, listOf("data"))
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val link = str(obj, "url") ?: return@mapNotNull null
            val description = str(obj, "description").orEmpty()
            val content = str(obj, "content").orEmpty()
            val preview = description.ifBlank { content.take(500) }
            DeepSeekSearch.Hit(
                title = str(obj, "title") ?: link,
                url = link,
                snippet = preview,
                summary = preview,
                content = content.ifBlank { description },
                siteName = null,
                date = null
            )
        }.take(limit)
    }

    private fun searchSearxng(base: String, key: String, query: String, limit: Int): List<DeepSeekSearch.Hit> {
        if (base.isBlank()) throw IllegalStateException("SearXNG 需要填写实例地址（例如 https://searx.be）")
        val parsed = base.trim().toHttpUrlOrNull()
            ?: throw IllegalStateException("SearXNG 接口地址无效：$base")
        val path = parsed.encodedPath.trimEnd('/')
        val suffix = if (path.endsWith("/search")) "" else "/search"
        val url = buildUrl(
            "SearXNG",
            parsed.toString(),
            suffix,
            listOf("q" to query, "format" to "json", "count" to limit.toString())
        )
        val headers: Map<String, String> =
            if (key.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key")
        val root = getJson("SearXNG", url, headers)
        val items = arrayAt("SearXNG", root, listOf("results"))
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val link = str(obj, "url") ?: return@mapNotNull null
            val content = str(obj, "content").orEmpty()
            DeepSeekSearch.Hit(
                title = str(obj, "title") ?: link,
                url = link,
                snippet = content,
                summary = content,
                content = content,
                siteName = str(obj, "engine"),
                date = str(obj, "publishedDate")
            )
        }.take(limit)
    }

    // ---------------------------------------------------------------- HTTP plumbing

    private fun requireKey(key: String, name: String): String {
        if (key.isBlank()) throw IllegalStateException("$name 需要填写 API Key")
        return key
    }

    private fun buildUrl(
        apiName: String,
        base: String,
        suffix: String,
        params: List<Pair<String, String>>
    ): String {
        val raw = base.trim().trimEnd('/') + suffix
        val parsed = raw.toHttpUrlOrNull()
            ?: throw IllegalStateException("$apiName 接口地址无效：$base")
        val builder = parsed.newBuilder()
        params.forEach { (name, value) -> builder.addQueryParameter(name, value) }
        return builder.build().toString()
    }

    private fun postJson(
        apiName: String,
        url: String,
        payload: String,
        headers: Map<String, String>
    ): JsonObject {
        val httpUrl = url.toHttpUrlOrNull()
            ?: throw IllegalStateException("$apiName 接口地址无效：$url")
        val builder = Request.Builder()
            .url(httpUrl)
            .post(payload.toRequestBody(jsonType))
            .header("Accept", "application/json")
        headers.forEach { (name, value) -> builder.header(name, value) }
        val body = execute(apiName, builder.build())
        return parseJsonObject(apiName, body)
    }

    private fun getJson(
        apiName: String,
        url: String,
        headers: Map<String, String>
    ): JsonObject {
        val httpUrl = url.toHttpUrlOrNull()
            ?: throw IllegalStateException("$apiName 接口地址无效：$url")
        val builder = Request.Builder()
            .url(httpUrl)
            .get()
            .header("Accept", "application/json")
        headers.forEach { (name, value) -> builder.header(name, value) }
        val body = execute(apiName, builder.build())
        return parseJsonObject(apiName, body)
    }

    private fun execute(apiName: String, request: Request): String {
        val (code, body) = try {
            client.newCall(request).execute().use { response ->
                response.code to response.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw IllegalStateException("$apiName 搜索网络错误：${e.message ?: e.javaClass.simpleName}", e)
        }
        if (code !in 200..299) {
            val detail = extractHttpErrorDetail(body)
            throw IllegalStateException(
                "$apiName 搜索请求失败（HTTP $code）" +
                    if (detail.isNullOrBlank()) "" else "：$detail"
            )
        }
        return body
    }

    private fun parseJsonObject(apiName: String, body: String): JsonObject {
        if (body.isBlank()) throw IllegalStateException("$apiName 返回了空响应")
        val element = try {
            json.parseToJsonElement(body)
        } catch (e: Exception) {
            throw IllegalStateException("$apiName 返回内容不是有效 JSON：${body.take(200)}", e)
        }
        val root = element as? JsonObject
            ?: throw IllegalStateException("$apiName 返回格式异常：顶层不是 JSON 对象")
        checkErrorPayload(apiName, root)
        return root
    }

    private fun checkErrorPayload(apiName: String, root: JsonObject) {
        val error = root["error"]
        if (error != null && error !is JsonNull) {
            throw IllegalStateException("$apiName 接口返回错误：${describeError(error)}")
        }
        val detail = root["detail"]
        if (detail != null && detail !is JsonNull && root["results"] == null && root["data"] == null) {
            throw IllegalStateException("$apiName 接口返回错误：${describeError(detail)}")
        }
    }

    private fun describeError(element: JsonElement): String = when (element) {
        is JsonObject -> str(element, "message") ?: str(element, "msg") ?: str(element, "detail")
            ?: str(element, "error") ?: element.toString().take(300)
        is JsonPrimitive -> element.content.ifBlank { element.toString().take(300) }
        else -> element.toString().take(300)
    }

    private fun extractHttpErrorDetail(body: String): String? {
        val text = body.trim()
        if (text.isEmpty()) return null
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        if (root != null) {
            val message = listOfNotNull(
                root["error"]?.takeIf { it !is JsonNull }?.let { describeError(it) },
                str(root, "message"),
                str(root, "msg"),
                root["detail"]?.takeIf { it !is JsonNull }?.let { describeError(it) }
            ).firstOrNull { it.isNotBlank() }
            if (!message.isNullOrBlank()) return message
        }
        return text.take(300)
    }

    private fun arrayAt(apiName: String, root: JsonObject, path: List<String>): JsonArray {
        val joined = path.joinToString(".")
        var cur: JsonElement = root
        var ok = true
        for (segment in path) {
            val obj = cur as? JsonObject
            if (obj == null) {
                ok = false
                break
            }
            val next = obj[segment]
            if (next == null || next is JsonNull) {
                ok = false
                break
            }
            cur = next
        }
        val array = if (ok) cur as? JsonArray else null
        if (array != null) return array
        val hint = str(root, "message") ?: str(root, "msg") ?: str(root, "detail")
        throw IllegalStateException(
            "$apiName 返回格式异常：未找到结果数组 $joined" +
                if (hint.isNullOrBlank()) "" else "（$hint）"
        )
    }

    private fun primitiveText(element: JsonElement?): String? {
        if (element == null || element is JsonNull) return null
        val primitive = element as? JsonPrimitive ?: return null
        return primitive.content.takeIf { it.isNotBlank() }
    }

    private fun str(obj: JsonObject, key: String): String? = primitiveText(obj[key])
}
