package com.atomind.chat.data.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Full-text index for the part of a conversation that was folded into a summary.
 *
 * The model can pull a detail back out through the `context_search` tool instead of the app
 * guessing what mattered. One file per conversation, deleted together with it.
 */
object ContextIndex {

    @Serializable
    private data class Entry(val id: String, val role: String, val text: String, val ts: Long)

    private const val MAX_HITS = 5
    private const val MAX_SNIPPET = 700

    private fun file(root: File, conversationId: String): File =
        File(File(root, "context"), "$conversationId.jsonl")

    fun append(root: File, conversationId: String, entries: List<Triple<String, String, String>>) {
        if (entries.isEmpty()) return
        runCatching {
            val f = file(root, conversationId)
            f.parentFile?.mkdirs()
            f.appendText(
                entries.joinToString("") { (id, role, text) ->
                    Json.encodeToString(
                        Entry.serializer(),
                        Entry(id, role, text.replace("\n", " "), System.currentTimeMillis())
                    ) + "\n"
                }
            )
        }
    }

    /**
     * Splits a query into searchable needles.
     *
     * Latin words are kept whole; CJK runs are cut into overlapping bigrams, because Chinese has no
     * spaces — treating the whole run as one needle made multi-word Chinese queries miss entirely.
     */
    private fun needlesOf(query: String): List<String> {
        val raw = query.trim()
        if (raw.isEmpty()) return emptyList()
        val needles = LinkedHashSet<String>()
        val latin = Regex("[A-Za-z0-9_+.#/-]{2,}")
        latin.findAll(raw).forEach { needles += it.value.lowercase() }
        raw.split(Regex("[^\\p{IsHan}]+")).forEach { run ->
            val han = run.trim()
            if (han.length == 1) {
                needles += han
            } else if (han.length > 1) {
                for (i in 0 until han.length - 1) needles += han.substring(i, i + 2)
            }
        }
        // Drop bigrams that only repeat the previous one; keeps scoring meaningful.
        return needles.toList()
    }

    fun search(root: File, conversationId: String, query: String, limit: Int = MAX_HITS): String {
        val needles = needlesOf(query)
        if (needles.isEmpty()) return ""
        val f = file(root, conversationId)
        if (!f.exists()) return ""

        data class Hit(val score: Double, val text: String, val role: String)

        val scored = f.useLines { lines ->
            lines.mapNotNull { line ->
                val entry = runCatching { Json.decodeFromString(Entry.serializer(), line) }.getOrNull()
                    ?: return@mapNotNull null
                val hay = entry.text.lowercase()
                var score = 0.0
                var distinct = 0
                needles.forEach { needle ->
                    val hits = countOccurrences(hay, needle)
                    if (hits > 0) {
                        distinct++
                        score += needle.length.toDouble().coerceAtMost(3.0) * (1.0 + 0.25 * (hits - 1).coerceAtMost(3))
                    }
                }
                if (distinct == 0) return@mapNotNull null
                // Reward entries that cover more of the query, and lightly favour the user's own words.
                score *= 1.0 + distinct.toDouble() / needles.size
                if (entry.role == "user") score *= 1.2
                Hit(score, entry.text, entry.role)
            }.toList()
        }.sortedByDescending { it.score }.take(limit)

        if (scored.isEmpty()) return ""
        return scored.joinToString("\n\n") { hit ->
            "[${hit.role}] ${hit.text.take(MAX_SNIPPET)}"
        }
    }

    private fun countOccurrences(haystack: String, needle: String): Int {
        if (needle.isEmpty()) return 0
        var count = 0
        var index = haystack.indexOf(needle)
        while (index >= 0 && count < 20) {
            count++
            index = haystack.indexOf(needle, index + needle.length)
        }
        return count
    }

    fun delete(root: File, conversationId: String) {
        runCatching { file(root, conversationId).delete() }
    }

    fun hasIndex(root: File, conversationId: String): Boolean =
        file(root, conversationId).let { it.exists() && it.length() > 0 }
}
