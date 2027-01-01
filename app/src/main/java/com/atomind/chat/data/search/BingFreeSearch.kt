package com.atomind.chat.data.search

import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Key-free web search backed by the public Bing results page (cn.bing.com). It needs no API key
 * and returns the same [DeepSeekSearch.Hit] shape the DeepSeek route produces, so the chat tool
 * loop and citation rendering work unchanged.
 *
 * Only the organic result list is parsed: title, URL and snippet. No page body is fetched, so
 * results are lighter than the DeepSeek route and carry no full-page content.
 */
object BingFreeSearch {

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .cookieJar(object : CookieJar {
            private val jar = java.util.concurrent.ConcurrentHashMap<String, List<Cookie>>()
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                jar[url.host] = cookies
            }
            override fun loadForRequest(url: HttpUrl): List<Cookie> =
                jar[url.host].orEmpty()
        })
        .build()

    private val h2Anchor = Regex(
        "<h2[^>]*>\\s*<a[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>\\s*</h2>",
        RegexOption.DOT_MATCHES_ALL
    )
    private val rssItem = Regex(
        "<item>(.*?)</item>",
        RegexOption.DOT_MATCHES_ALL
    )
    private val rssTitle = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
    private val rssLink = Regex("<link>(.*?)</link>", RegexOption.DOT_MATCHES_ALL)
    private val rssDesc = Regex("<description>(.*?)</description>", RegexOption.DOT_MATCHES_ALL)
    private val anyAnchor = Regex(
        "<a[^>]*href=\"(https?://[^\"]+)\"[^>]*>(.*?)</a>",
        RegexOption.DOT_MATCHES_ALL
    )
    private val paragraph = Regex(
        "<p[^>]*>(.*?)</p>",
        RegexOption.DOT_MATCHES_ALL
    )
    private val tag = Regex("<[^>]+>")
    private val whitespace = Regex("\\s+")

    /**
     * Searches Bing for [query] and returns up to [count] organic results.
     *
     * Throws with a readable message on HTTP failure, empty/unparseable response or network error,
     * so the caller can surface the real cause instead of silently returning no results.
     */
    suspend fun search(query: String, count: Int = 6): List<DeepSeekSearch.Hit> =
        withContext(Dispatchers.IO) {
            val limit = count.coerceIn(1, 20)
            val encoded = URLEncoder.encode(query, "UTF-8")
            // Primary: Bing RSS endpoint (?format=rss) is far cleaner, smaller, and immune to
            // Bing's HTML layout/JS obfuscation changes.
            val rssUrl = "https://cn.bing.com/search?q=$encoded&count=$limit&setlang=zh-CN&format=rss"
            val rssBody = runCatching { fetchText(rssUrl, accept = "application/rss+xml,application/xml,text/xml;q=0.9,*/*;q=0.8") }.getOrNull()
            if (!rssBody.isNullOrBlank()) {
                val rssHits = parseRss(rssBody, limit)
                if (rssHits.isNotEmpty()) return@withContext rssHits
            }
            // Fallback 1: HTML search page on cn.bing.com
            val htmlUrl = "https://cn.bing.com/search?q=$encoded&count=$limit&setlang=zh-CN"
            val htmlBody = fetchText(htmlUrl, accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            val htmlHits = parse(htmlBody, limit)
            if (htmlHits.isNotEmpty()) return@withContext htmlHits
            // Fallback 2: global www.bing.com RSS
            val globalRss = runCatching {
                fetchText("https://www.bing.com/search?q=$encoded&count=$limit&format=rss", accept = "application/rss+xml,application/xml,text/xml;q=0.9,*/*;q=0.8")
            }.getOrNull()
            if (!globalRss.isNullOrBlank()) {
                val globalHits = parseRss(globalRss, limit)
                if (globalHits.isNotEmpty()) return@withContext globalHits
            }
            emptyList()
        }

    private fun fetchText(url: String, accept: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .header("Accept", accept)
            .get()
            .build()
        val (code, body) = try {
            client.newCall(request).execute().use { response ->
                response.code to response.body?.string().orEmpty()
            }
        } catch (e: Exception) {
            throw IllegalStateException("Bing search network error: ${e.message ?: e.javaClass.simpleName}", e)
        }
        if (code !in 200..299) {
            throw IllegalStateException("Bing search HTTP $code")
        }
        if (body.isBlank()) {
            throw IllegalStateException("Bing returned an empty response")
        }
        return body
    }

    /** Parses Bing RSS XML (`?format=rss`) `<item>` blocks. */
    internal fun parseRss(xml: String, limit: Int): List<DeepSeekSearch.Hit> {
        val hits = ArrayList<DeepSeekSearch.Hit>(limit)
        for (match in rssItem.findAll(xml)) {
            if (hits.size >= limit) break
            val item = match.groupValues[1]
            val rawUrl = rssLink.find(item)?.groupValues?.get(1)?.let { cleanText(it) }.orEmpty()
            if (rawUrl.isBlank() || !rawUrl.startsWith("http")) continue
            val title = rssTitle.find(item)?.groupValues?.get(1)?.let { cleanText(it) }.orEmpty()
            if (title.isBlank()) continue
            val snippet = rssDesc.find(item)?.groupValues?.get(1)?.let { cleanText(it) }.orEmpty()
            hits.add(
                DeepSeekSearch.Hit(
                    title = title,
                    url = rawUrl,
                    snippet = snippet,
                    summary = snippet,
                    content = "",
                    siteName = null,
                    date = null
                )
            )
        }
        return hits
    }

    /** Parses the organic `b_algo` blocks of a Bing results page. */
    internal fun parse(html: String, limit: Int): List<DeepSeekSearch.Hit> {
        val blocks = html.split(Regex("class=[\"']b_algo")).drop(1)
        val hits = ArrayList<DeepSeekSearch.Hit>(limit)
        for (block in blocks) {
            if (hits.size >= limit) break
            val anchor = h2Anchor.find(block) ?: anyAnchor.find(block) ?: continue
            val rawUrl = anchor.groupValues[1].trim()
            if (rawUrl.startsWith("javascript:", ignoreCase = true) || rawUrl.startsWith("#")) continue
            // Skip Bing internal redirects/ads if empty.
            val cleanUrl = cleanText(rawUrl)
            val title = cleanText(anchor.groupValues[2])
            if (title.isBlank()) continue
            val snippet = paragraph.find(block)?.let { cleanText(it.groupValues[1]) }.orEmpty()
            hits.add(
                DeepSeekSearch.Hit(
                    title = title,
                    url = cleanUrl,
                    snippet = snippet,
                    summary = snippet,
                    content = "",
                    siteName = null,
                    date = null
                )
            )
        }
        return hits
    }

    /** Strips tags, decodes common HTML entities and collapses whitespace. */
    internal fun cleanText(raw: String): String {
        var text = raw
        text = text.replace("<!--", "").replace("-->", "")
        text = text.replace(Regex("<script[^>]*>.*?</script>", RegexOption.DOT_MATCHES_ALL), " ")
        text = text.replace(Regex("<style[^>]*>.*?</style>", RegexOption.DOT_MATCHES_ALL), " ")
        text = tag.replace(text, " ")
        text = text
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&ensp;", " ")
            .replace("&emsp;", " ")
            .replace("&#0183;", "·")
            .replace("&#183;", "·")
            .replace("&hellip;", "…")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
        text = whitespace.replace(text, " ").trim()
        return text
    }
}
