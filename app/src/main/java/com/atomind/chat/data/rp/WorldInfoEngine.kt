package com.atomind.chat.data.rp

import com.atomind.chat.data.context.ContextBudget

/**
 * Result of evaluating all active world books against the recent conversation window.
 *
 * - [constantText] holds always-on (constant) entries. Put it in the STATIC system prefix so the
 *   KV cache prefix stays stable across turns.
 * - [dynamicText] holds keyword-triggered entries. Put it at the END of the latest user turn (or
 *   the tail of the request) so earlier cached prefix tokens are never invalidated.
 */
data class EvaluatedLore(
    val constantText: String = "",
    val dynamicText: String = "",
    val matchedCount: Int = 0
)

object WorldInfoEngine {

    /**
     * Evaluates every enabled entry of [books] against [recentMessages].
     *
     * Matching is substring-based (no whole-word requirement) which suits Chinese text, honors each
     * entry's [LoreEntry.caseSensitive], and supports [LoreEntry.useRegex] with invalid patterns
     * silently ignored. Entries that match are sorted deterministically by insertionOrder then id and
     * trimmed to [tokenBudget].
     */
    fun evaluate(
        books: List<WorldBook>,
        recentMessages: List<String>,
        tokenBudget: Int = 2048
    ): EvaluatedLore {
        return collect(books, recentMessages, tokenBudget)
    }

    private fun collect(
        books: List<WorldBook>,
        recentMessages: List<String>,
        tokenBudget: Int
    ): EvaluatedLore {
        val constant = mutableListOf<LoreEntry>()
        val dynamic = mutableListOf<LoreEntry>()

        for (book in books) {
            val window = recentMessages.takeLast(book.scanDepth.coerceAtLeast(1))
            val windowText = window.joinToString("\n")
            for (entry in book.entries) {
                if (!entry.enabled) continue
                if (entry.constant) {
                    if (entry.content.isNotBlank()) constant.add(entry)
                    continue
                }
                if (entry.keys.isEmpty()) continue
                val primaryHit = entry.keys.any { key -> matches(key, windowText, entry) }
                if (!primaryHit) continue
                if (entry.selective && entry.secondaryKeys.isNotEmpty()) {
                    val secondaryHit = entry.secondaryKeys.any { key -> matches(key, windowText, entry) }
                    if (!secondaryHit) continue
                }
                if (entry.content.isNotBlank()) dynamic.add(entry)
            }
        }

        val sortedConstant = constant.sortedWith(compareBy<LoreEntry> { it.insertionOrder }.thenBy { it.id })
        val sortedDynamic = dynamic.sortedWith(compareBy<LoreEntry> { it.insertionOrder }.thenBy { it.id })

        var remaining = tokenBudget.coerceAtLeast(0)
        val constantParts = mutableListOf<String>()
        for (entry in sortedConstant) {
            val tokens = ContextBudget.estimateTokens(entry.content)
            if (tokens > remaining) continue
            remaining -= tokens
            constantParts.add(entry.content)
        }
        val dynamicParts = mutableListOf<String>()
        for (entry in sortedDynamic) {
            val tokens = ContextBudget.estimateTokens(entry.content)
            if (tokens > remaining) continue
            remaining -= tokens
            dynamicParts.add(entry.content)
        }

        return EvaluatedLore(
            constantText = constantParts.joinToString("\n\n"),
            dynamicText = dynamicParts.joinToString("\n\n"),
            matchedCount = constantParts.size + dynamicParts.size
        )
    }

    private fun matches(key: String, text: String, entry: LoreEntry): Boolean {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return false
        // Support SillyTavern /pattern/flags regex literals even when useRegex wasn't set.
        if (trimmed.length >= 3 && trimmed.startsWith("/")) {
            val lastSlash = trimmed.lastIndexOf('/')
            if (lastSlash > 0) {
                val pattern = trimmed.substring(1, lastSlash)
                val flags = trimmed.substring(lastSlash + 1)
                if (flags.all { it in "igmsu" }) {
                    return try {
                        val opts = buildSet {
                            if ('i' in flags || !entry.caseSensitive) add(RegexOption.IGNORE_CASE)
                            if ('m' in flags) add(RegexOption.MULTILINE)
                            if ('s' in flags) add(RegexOption.DOT_MATCHES_ALL)
                        }
                        Regex(pattern, opts).containsMatchIn(text)
                    } catch (_: Exception) {
                        false
                    }
                }
            }
        }
        if (entry.useRegex) {
            return try {
                val options = if (entry.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
                Regex(trimmed, options).containsMatchIn(text)
            } catch (_: Exception) {
                false
            }
        }
        // Also tolerate comma-separated keywords stored inside an already-saved entry.
        val parts = trimmed.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }
        return parts.any { part ->
            if (entry.caseSensitive) text.contains(part) else text.contains(part, ignoreCase = true)
        }
    }
}
