package com.atomind.chat.data.context

import com.atomind.chat.data.model.ChatMessage
import com.atomind.chat.data.model.Conversation
import com.atomind.chat.data.model.Role

/**
 * Rough token accounting for deciding when a conversation needs to be compacted.
 *
 * We deliberately do not ship a tokenizer: an approximation within a few percent is enough for a
 * 65% threshold, and the cheap estimate never blocks the request path.
 */
object ContextBudget {

    /** Tokens the compaction request itself may need, so it never fails on a full window. */
    private const val RESERVED_FOR_SUMMARY = 1_200

    /**
     * Practical ceiling for automatic compaction. A 1M-token model would otherwise never reach
     * 65% in a normal chat (the transcript would keep growing forever). The desktop backend uses
     * the same 32k config cap, so both clients fold at roughly the same point regardless of the
     * model's advertised context window.
     */
    private const val MAX_EFFECTIVE_WINDOW = 32_000

    fun estimateTokens(text: String): Int {
        if (text.isEmpty()) return 0
        var cjk = 0
        var other = 0
        for (ch in text) {
            if (ch.code in 0x2E80..0x9FFF || ch.code in 0xF900..0xFAFF || ch.code in 0xFF00..0xFF60) cjk++ else other++
        }
        return cjk + (other + 3) / 4 + 1
    }

    fun messageTokens(message: ChatMessage): Int {
        var total = estimateTokens(message.text)
        message.attachments.forEach { total += 220 }
        return total
    }

    fun conversationTokens(conversation: Conversation, systemPrompt: String?): Int {
        var total = estimateTokens(systemPrompt.orEmpty())
        conversation.messages.forEach { total += messageTokens(it) }
        return total
    }

    /**
     * Tokens actually available for history: model window minus the room a future response and a
     * summary may need. This only governs when history is compacted; it is never sent as an output
     * limit. Falls back to 32k when the catalogue has no value for a model.
     */
    fun effectiveBudget(contextWindow: Int?, maxEffectiveWindow: Int = MAX_EFFECTIVE_WINDOW): Int {
        val cap = maxEffectiveWindow.coerceIn(8_000, 200_000)
        val window = if (contextWindow != null && contextWindow > 0) contextWindow else cap
        val capped = window.coerceAtMost(cap)
        return (capped - RESERVED_FOR_SUMMARY).coerceAtLeast(4_000)
    }

    /** Last message index that may be folded, so that [keep] exchanges stay verbatim. */
    fun foldableUpTo(messages: List<ChatMessage>, keep: Int): Int {
        val userIndexes = messages.indices.filter { messages[it].role == Role.USER }
        if (userIndexes.size <= keep) return -1
        return userIndexes[userIndexes.size - keep] - 1
    }
}
