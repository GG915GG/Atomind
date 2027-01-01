package com.atomind.chat.data.store

import com.atomind.chat.data.net.Net
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * One durable agent memory entry written exclusively by the model via the `agent_memory` tool.
 * Stored on-device in `filesDir/agent_memory.json`. Users can inspect, delete, or wipe entries,
 * but never manually create or edit them.
 */
@Serializable
data class MemoryEntry(
    val id: String,
    val content: String,
    val category: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

/** Outcome returned by [MemoryStore] mutators for structured tool receipts. */
data class MemoryWriteResult(
    val ok: Boolean,
    val entry: MemoryEntry? = null,
    val count: Int = 0,
    val note: String = "",
    val truncated: Boolean = false,
    val duplicate: Boolean = false,
    val limitReached: Boolean = false,
    val notFound: Boolean = false
)

/**
 * Atomic JSON persistence for agent long-term memory with strict anti-bloat caps:
 * - At most [MAX_ENTRIES] entries.
 * - Each entry trimmed, newline-collapsed, and capped at [MAX_ENTRY_CHARS] characters.
 * - Total content across all entries capped at [MAX_TOTAL_CHARS] characters.
 * - Normalized case/whitespace deduplication on save and update.
 */
class MemoryStore(root: File) {

    companion object {
        const val FILE_NAME = "agent_memory.json"
        const val MAX_ENTRIES = 40
        const val MAX_ENTRY_CHARS = 240
        const val MAX_TOTAL_CHARS = 3600

        val ALLOWED_CATEGORIES = setOf("preference", "profile", "project", "workflow", "other")

        /** Collapses internal whitespace and newlines into single spaces and trims ends. */
        fun normalizeContent(raw: String): String =
            raw.replace(Regex("\\s+"), " ").trim()

        /** Canonical comparison key for lightweight deduplication. */
        fun dedupeKey(content: String): String =
            normalizeContent(content).lowercase(Locale.ROOT)

        /** Normalizes optional category into one of [ALLOWED_CATEGORIES] or empty string. */
        fun normalizeCategory(raw: String?): String {
            val key = raw.orEmpty().trim().lowercase(Locale.ROOT)
            return if (key in ALLOWED_CATEGORIES) key else if (key.isBlank()) "" else "other"
        }
    }

    private val file = File(root, FILE_NAME)
    private val lock = Any()
    private var entries: MutableList<MemoryEntry> = readFromDisk().toMutableList()

    private fun readFromDisk(): List<MemoryEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            Net.json.decodeFromString(ListSerializer(MemoryEntry.serializer()), file.readText())
        }.getOrDefault(emptyList())
            .mapNotNull { entry ->
                val cleaned = normalizeContent(entry.content)
                if (entry.id.isBlank() || cleaned.isEmpty()) null
                else entry.copy(
                    content = cleaned.take(MAX_ENTRY_CHARS),
                    category = normalizeCategory(entry.category)
                )
            }
            .sortedByDescending { it.updatedAt }
            .take(MAX_ENTRIES)
    }

    private fun writeToDisk(snapshot: List<MemoryEntry>) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(Net.json.encodeToString(ListSerializer(MemoryEntry.serializer()), snapshot))
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    private fun shortId(): String = "m" + UUID.randomUUID().toString().replace("-", "").take(8)

    /** Snapshot sorted newest-first. */
    fun list(): List<MemoryEntry> = synchronized(lock) {
        entries.sortedByDescending { it.updatedAt }
    }

    fun count(): Int = synchronized(lock) { entries.size }

    /** Replaces all memory entries atomically (used by full backup import). */
    fun replaceAll(newEntries: List<MemoryEntry>) = synchronized(lock) {
        val cleaned = newEntries
            .mapNotNull { entry ->
                val c = normalizeContent(entry.content)
                if (entry.id.isBlank() || c.isEmpty()) null
                else entry.copy(
                    content = c.take(MAX_ENTRY_CHARS),
                    category = normalizeCategory(entry.category)
                )
            }
            .sortedByDescending { it.updatedAt }
            .take(MAX_ENTRIES)
        entries = cleaned.toMutableList()
        writeToDisk(cleaned)
    }

    fun save(rawContent: String, rawCategory: String? = null): MemoryWriteResult = synchronized(lock) {
        val normalized = normalizeContent(rawContent)
        if (normalized.isEmpty()) {
            return MemoryWriteResult(ok = false, count = entries.size, note = "content is empty")
        }
        val truncated = normalized.length > MAX_ENTRY_CHARS
        val finalContent = if (truncated) normalized.take(MAX_ENTRY_CHARS).trimEnd() else normalized
        val key = dedupeKey(finalContent)
        val category = normalizeCategory(rawCategory)

        entries.firstOrNull { dedupeKey(it.content) == key }?.let { existing ->
            return MemoryWriteResult(
                ok = false,
                entry = existing,
                count = entries.size,
                duplicate = true,
                note = "duplicate of existing entry [${existing.id}]; use update or skip"
            )
        }

        if (entries.size >= MAX_ENTRIES) {
            return MemoryWriteResult(
                ok = false,
                count = entries.size,
                limitReached = true,
                note = "memory limit reached ($MAX_ENTRIES/$MAX_ENTRIES); delete or update an obsolete entry first"
            )
        }

        val totalAfter = entries.sumOf { it.content.length } + finalContent.length
        if (totalAfter > MAX_TOTAL_CHARS) {
            return MemoryWriteResult(
                ok = false,
                count = entries.size,
                limitReached = true,
                note = "total memory char cap reached ($MAX_TOTAL_CHARS chars); condense or delete old entries first"
            )
        }

        val entry = MemoryEntry(
            id = shortId(),
            content = finalContent,
            category = category,
            updatedAt = System.currentTimeMillis()
        )
        entries.add(0, entry)
        writeToDisk(entries.toList())
        val note = if (truncated) {
            "saved (truncated to $MAX_ENTRY_CHARS chars; rewrite more concisely with update if needed)"
        } else {
            "saved"
        }
        return MemoryWriteResult(
            ok = true,
            entry = entry,
            count = entries.size,
            truncated = truncated,
            note = note
        )
    }

    fun update(id: String, rawContent: String, rawCategory: String? = null): MemoryWriteResult = synchronized(lock) {
        val targetId = id.trim()
        val index = entries.indexOfFirst { it.id == targetId }
        if (index < 0) {
            return MemoryWriteResult(
                ok = false,
                count = entries.size,
                notFound = true,
                note = "entry [$targetId] not found"
            )
        }
        val normalized = normalizeContent(rawContent)
        if (normalized.isEmpty()) {
            return MemoryWriteResult(ok = false, count = entries.size, note = "content is empty")
        }
        val truncated = normalized.length > MAX_ENTRY_CHARS
        val finalContent = if (truncated) normalized.take(MAX_ENTRY_CHARS).trimEnd() else normalized
        val key = dedupeKey(finalContent)

        entries.firstOrNull { it.id != targetId && dedupeKey(it.content) == key }?.let { other ->
            return MemoryWriteResult(
                ok = false,
                entry = other,
                count = entries.size,
                duplicate = true,
                note = "matches existing entry [${other.id}]; delete [$targetId] instead of duplicating"
            )
        }

        val existing = entries[index]
        val totalAfter = entries.sumOf { it.content.length } - existing.content.length + finalContent.length
        if (totalAfter > MAX_TOTAL_CHARS) {
            return MemoryWriteResult(
                ok = false,
                count = entries.size,
                limitReached = true,
                note = "total memory char cap reached ($MAX_TOTAL_CHARS chars); condense or delete old entries first"
            )
        }

        val nextCategory = if (rawCategory.isNullOrBlank()) existing.category else normalizeCategory(rawCategory)
        val updated = existing.copy(
            content = finalContent,
            category = nextCategory,
            updatedAt = System.currentTimeMillis()
        )
        entries.removeAt(index)
        entries.add(0, updated)
        writeToDisk(entries.toList())
        val note = if (truncated) {
            "updated (truncated to $MAX_ENTRY_CHARS chars; rewrite more concisely with update if needed)"
        } else {
            "updated"
        }
        return MemoryWriteResult(
            ok = true,
            entry = updated,
            count = entries.size,
            truncated = truncated,
            note = note
        )
    }

    fun delete(id: String): MemoryWriteResult = synchronized(lock) {
        val targetId = id.trim()
        val index = entries.indexOfFirst { it.id == targetId }
        if (index < 0) {
            return MemoryWriteResult(
                ok = false,
                count = entries.size,
                notFound = true,
                note = "entry [$targetId] not found"
            )
        }
        val removed = entries.removeAt(index)
        writeToDisk(entries.toList())
        return MemoryWriteResult(
            ok = true,
            entry = removed,
            count = entries.size,
            note = "deleted"
        )
    }

    fun clear() = synchronized(lock) {
        entries.clear()
        runCatching {
            if (file.exists()) file.delete()
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            if (tmp.exists()) tmp.delete()
        }
    }

    /**
     * Renders the compact AGENTS.md-style snapshot fed on the first turn of a session
     * or immediately after context compaction. Returns an empty string when empty.
     */
    fun renderForPrompt(): String = synchronized(lock) {
        if (entries.isEmpty()) return ""
        val ordered = entries.sortedByDescending { it.updatedAt }
        buildString {
            append("<agent-memory>\n")
            ordered.forEach { entry ->
                append("- [").append(entry.id).append("] ").append(entry.content).append('\n')
            }
            append("</agent-memory>")
        }
    }
}
