package com.atomind.chat.data.skills

import com.atomind.chat.data.net.Net
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.util.Locale
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * On-device persistence for agent skills, stored as JSON at `filesDir/skills/skills.json`.
 *
 * All access is serialized through a [ReentrantLock]; every mutation is written to a sibling
 * temp file first and then renamed over the target, so a crash mid-write can never leave a
 * half-written catalog behind. A corrupt or unreadable file degrades to an empty list.
 */
class SkillStore(root: File) {

    companion object {
        const val DIR_NAME = "skills"
        const val FILE_NAME = "skills.json"
        const val MAX_NAME_CHARS = 80
        const val MAX_DESCRIPTION_CHARS = 400
    }

    private val dir = File(root, DIR_NAME)
    private val file = File(dir, FILE_NAME)
    private val tmpFile = File(dir, "$FILE_NAME.tmp")
    private val lock = ReentrantLock()
    private var entries: MutableList<SkillEntry> = readFromDisk().toMutableList()

    private fun readFromDisk(): List<SkillEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            Net.json.decodeFromString(ListSerializer(SkillEntry.serializer()), file.readText())
        }.getOrDefault(emptyList())
            .mapNotNull { entry ->
                val name = entry.name.trim()
                val content = entry.content.trim()
                if (name.isEmpty() || content.isEmpty()) null
                else entry.copy(
                    id = entry.id.ifBlank { newSkillId() },
                    name = name.take(MAX_NAME_CHARS),
                    description = entry.description.trim().take(MAX_DESCRIPTION_CHARS),
                    content = content
                )
            }
            .distinctBy { it.id }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    private fun writeToDisk(snapshot: List<SkillEntry>) {
        runCatching {
            dir.mkdirs()
            tmpFile.writeText(
                Net.json.encodeToString(ListSerializer(SkillEntry.serializer()), snapshot)
            )
            if (file.exists()) file.delete()
            if (!tmpFile.renameTo(file)) {
                file.writeText(tmpFile.readText())
                tmpFile.delete()
            }
        }
    }

    private fun snapshot(): List<SkillEntry> = entries.sortedBy { it.name.lowercase(Locale.ROOT) }

    /** All installed skills, ordered by name (stable order keeps the catalog prompt cache-friendly). */
    fun list(): List<SkillEntry> = lock.withLock { snapshot() }

    fun count(): Int = lock.withLock { entries.size }

    /**
     * Inserts a new skill or replaces the existing one with the same id. A blank id is assigned a
     * fresh one; an entry whose name is blank or whose content is empty is rejected (returns null).
     */
    fun save(entry: SkillEntry): SkillEntry? = lock.withLock {
        val name = entry.name.trim().take(MAX_NAME_CHARS)
        val content = entry.content.trim()
        if (name.isEmpty() || content.isEmpty()) return@withLock null
        val description = entry.description.trim().take(MAX_DESCRIPTION_CHARS)
        val id = entry.id.trim().ifBlank { newSkillId() }
        val updated = entry.copy(
            id = id,
            name = name,
            description = description,
            content = content,
            updatedAt = System.currentTimeMillis()
        )
        val index = entries.indexOfFirst { it.id == id }
        if (index >= 0) entries[index] = updated else entries.add(updated)
        writeToDisk(snapshot())
        updated
    }

    fun delete(id: String) = lock.withLock {
        val targetId = id.trim()
        val removed = entries.removeAll { it.id == targetId }
        if (removed) writeToDisk(snapshot())
    }

    fun setEnabled(id: String, enabled: Boolean) = lock.withLock {
        val targetId = id.trim()
        val index = entries.indexOfFirst { it.id == targetId }
        if (index < 0) return@withLock
        if (entries[index].enabled == enabled) return@withLock
        entries[index] = entries[index].copy(enabled = enabled)
        writeToDisk(snapshot())
    }

    /**
     * Parses a `SKILL.md` document and stores it. A skill with the same name (case-insensitive)
     * is refreshed in place — its id, enabled flag and position are preserved — otherwise a new
     * entry is appended. Returns the stored entry, or null when the document is unusable.
     */
    fun importMarkdown(raw: String, fileName: String): SkillEntry? {
        val parsed = parseSkillMarkdown(raw, fileName) ?: return null
        return lock.withLock {
            val existing = entries.firstOrNull {
                it.name.equals(parsed.name, ignoreCase = true)
            }
            val candidate = if (existing != null) {
                existing.copy(
                    name = parsed.name,
                    description = parsed.description.ifBlank { existing.description },
                    content = parsed.content,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                parsed.copy(updatedAt = System.currentTimeMillis())
            }
            val index = entries.indexOfFirst { it.id == candidate.id }
            if (index >= 0) entries[index] = candidate else entries.add(candidate)
            writeToDisk(snapshot())
            candidate
        }
    }

    /** Replaces the whole catalog atomically (for backup restore / tests). */
    fun replaceAll(newEntries: List<SkillEntry>) = lock.withLock {
        entries = newEntries
            .filter { it.name.isNotBlank() && it.content.isNotBlank() }
            .map { it.copy(id = it.id.ifBlank { newSkillId() }) }
            .distinctBy { it.id }
            .toMutableList()
        writeToDisk(snapshot())
    }
}