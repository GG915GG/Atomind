package com.atomind.chat.data.memory

import com.atomind.chat.data.provider.ToolSpec
import com.atomind.chat.data.store.MemoryStore
import com.atomind.chat.data.store.MemoryWriteResult
import org.json.JSONObject

/**
 * Model-facing `agent_memory` tool definition, strict anti-bloat policy, and executor.
 *
 * Exposed in `request.tools` ONLY when `settings.agentMemoryEnabled && !settings.incognito`.
 * When disabled or in incognito mode, neither the policy text nor the `<agent-memory>` snapshot
 * nor this tool schema is sent to the model.
 */
object AgentMemoryTool {
    const val TOOL_NAME = "agent_memory"
    const val MEMORY_SNAPSHOT_TAG = "<agent-memory>"

    /**
     * Compact static policy appended to the system prompt only while memory is enabled and
     * non-incognito. Kept static across turns so the provider KV-cache prefix stays intact.
     */
    const val POLICY_PROMPT = """Long-term memory (`$TOOL_NAME`):
You may see an `<agent-memory>` snapshot at the start of a chat or after context compaction. Use it naturally as persistent user context without awkwardly repeating it back.
Save anything helpful and broadly reusable across future chats — whenever the user shares info that would make later conversations smoother or more accurate, proactively call `save` or `update` (each entry concise, <= ${MemoryStore.MAX_ENTRY_CHARS} chars, max ${MemoryStore.MAX_ENTRIES} entries):
- Good examples (DO save):
  * Profile & life context: "Android developer; uses a Redmi phone; lives in Asia/Shanghai timezone."
  * Reply style & preferences: "Prefers concise, direct Chinese answers with bullet points and no fluff."
  * Tech stack & tools: "Uses Kotlin, Jetpack Compose, Gradle, and Python via `py -3` on Windows."
  * Ongoing projects & conventions: "PrismChat (Atomind) must always build the perf variant, never debug."
  * Reusable workflow & personal habits: "Likes comparing design references side by side before implementing."
  * Interests & long-term goals: "Studying photography / learning Japanese / building a personal AI chat app."
- Bad examples (DO NOT save):
  * Greetings, passing moods, or small talk ("Good morning", "I'm tired today").
  * One-off task details, temporary drafts, raw logs, or long code dumps.
  * Passwords, API keys, tokens, bank cards, or other sensitive credentials.
  * Unconfirmed guesses or exact duplicates already in `<agent-memory>`.
When existing info changes or conflicts, use `update` instead of adding a duplicate. When the user asks to forget something, call `delete` immediately. Keep each entry tight, factual, and self-contained."""

    val TOOL_SPEC: ToolSpec = ToolSpec(
        name = TOOL_NAME,
        description = "Manage compact, cross-session long-term memory entries. " +
            "Proactively SAVE/UPDATE helpful, broadly reusable user context that benefits future chats — " +
            "profile, interests, goals, devices/timezone, reply style/preferences, tech stack, ongoing projects, " +
            "and recurring workflows (<= ${MemoryStore.MAX_ENTRY_CHARS} chars per entry). " +
            "Good: 'Prefers concise Chinese replies'; 'Android dev using Kotlin + Compose'; 'Atomind builds perf, not debug'. " +
            "Bad: 'Hello', 'I feel sleepy today', one-off homework/drafts, raw logs/code dumps, API keys/passwords, guesses, or duplicates. " +
            "Prefer update/delete to keep entries fresh and non-redundant; delete immediately when asked to forget.",
        parametersJson = """{"type":"object","properties":{"action":{"type":"string","enum":["save","update","delete"],"description":"save creates a new entry; update replaces an existing entry by id; delete removes an entry by id."},"content":{"type":"string","description":"Required for save/update. One concise sentence (<= 240 chars), high-density and self-contained. No greetings, logs, or secrets."},"id":{"type":"string","description":"Required for update/delete. Exact entry id from <agent-memory>, e.g. m1a2b3c4d."},"category":{"type":"string","enum":["preference","profile","project","workflow","other"],"description":"Optional category for organization."}},"required":["action"]}"""
    )

    data class ExecutionOutcome(
        val ok: Boolean,
        val action: String,
        val summary: String,
        val toolText: String
    )

    fun execute(store: MemoryStore, args: JSONObject): ExecutionOutcome {
        val action = args.optString("action").trim().lowercase()
        val id = args.optString("id").trim()
        val content = args.optString("content")
        val category = args.optString("category").takeIf { it.isNotBlank() }

        val result: MemoryWriteResult = when (action) {
            "save" -> {
                if (content.isBlank()) {
                    return receipt(ok = false, action = action, id = "", store = store, note = "content is required for save", summary = "")
                }
                store.save(content, category)
            }
            "update" -> {
                if (id.isBlank()) {
                    return receipt(ok = false, action = action, id = "", store = store, note = "id is required for update", summary = "")
                }
                if (content.isBlank()) {
                    return receipt(ok = false, action = action, id = id, store = store, note = "content is required for update", summary = "")
                }
                store.update(id, content, category)
            }
            "delete" -> {
                if (id.isBlank()) {
                    return receipt(ok = false, action = action, id = "", store = store, note = "id is required for delete", summary = "")
                }
                store.delete(id)
            }
            else -> {
                return receipt(
                    ok = false,
                    action = action.ifBlank { "unknown" },
                    id = id,
                    store = store,
                    note = "invalid action; expected save, update, or delete",
                    summary = ""
                )
            }
        }

        val receiptId = result.entry?.id ?: id
        val summary = result.entry?.content.orEmpty().ifBlank { receiptId }
        return receipt(
            ok = result.ok,
            action = action,
            id = receiptId,
            store = store,
            note = result.note,
            summary = summary
        )
    }

    private fun receipt(
        ok: Boolean,
        action: String,
        id: String,
        store: MemoryStore,
        note: String,
        summary: String
    ): ExecutionOutcome {
        val json = JSONObject()
            .put("ok", ok)
            .put("action", action)
            .put("id", id)
            .put("count", store.count())
            .put("max", MemoryStore.MAX_ENTRIES)
            .put("note", note)
        return ExecutionOutcome(
            ok = ok,
            action = action,
            summary = summary.take(80),
            toolText = json.toString()
        )
    }
}