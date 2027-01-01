package com.atomind.chat.data.store

import com.atomind.chat.data.model.Conversation
import com.atomind.chat.data.model.ConversationSummary
import com.atomind.chat.data.net.Net
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Conversations live as one JSON file each (append-only rewrite on save), with an index file for
 * the drawer so listing never touches message bodies.
 */
class ConversationStore(private val root: File) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        prettyPrint = false
    }

    private val dir: File = File(root, "conversations").apply { mkdirs() }
    private val indexFile: File = File(root, "conversation-index.json")
    private val cache = ConcurrentHashMap<String, Conversation>()
    private var index: MutableList<ConversationSummary> = loadIndex()

    private fun loadIndex(): MutableList<ConversationSummary> {
        if (!indexFile.exists()) return mutableListOf()
        return try {
            json.decodeFromString(
                ListSerializer(ConversationSummary.serializer()),
                indexFile.readText()
            ).toMutableList()
        } catch (_: Exception) {
            rebuildIndex()
        }
    }

    private fun rebuildIndex(): MutableList<ConversationSummary> {
        val list = mutableListOf<ConversationSummary>()
        dir.listFiles { f -> f.extension == "json" }?.forEach { f ->
            runCatching { load(f.nameWithoutExtension) }.getOrNull()?.let { list += it.summary() }
        }
        list.sortByDescending { it.updatedAt }
        index = list
        persistIndex()
        return list
    }

    private fun persistIndex() {
        runCatching {
            val tmp = File(root, "conversation-index.json.tmp")
            tmp.writeText(json.encodeToString(ListSerializer(ConversationSummary.serializer()), index.toList()))
            if (indexFile.exists()) indexFile.delete()
            tmp.renameTo(indexFile)
        }
    }

    fun list(): List<ConversationSummary> = index.sortedByDescending { it.updatedAt }

    fun load(id: String): Conversation? {
        cache[id]?.let { return it }
        val f = File(dir, "$id.json")
        if (!f.exists()) return null
        val conv = try {
            json.decodeFromString(Conversation.serializer(), f.readText())
        } catch (_: Exception) {
            null
        } ?: return null
        // Agent turns from earlier builds were stored as ordinary messages; hide them the same way
        // the runtime hides the current ones so old transcripts stay readable.
        val migrated = conv.copy(messages = conv.messages.map { message ->
            val toolTurn = message.text.trimStart().startsWith("{\"tool\"") ||
                message.text.startsWith("[工具结果")
            if (!message.internal && toolTurn) message.copy(internal = true) else message
        })
        cache[id] = migrated
        if (migrated != conv) save(migrated)
        return migrated
    }

    fun save(conversation: Conversation) {
        cache[conversation.id] = conversation
        runCatching {
            val f = File(dir, "${conversation.id}.json")
            val tmp = File(dir, "${conversation.id}.json.tmp")
            tmp.writeText(json.encodeToString(Conversation.serializer(), conversation))
            if (f.exists()) f.delete()
            tmp.renameTo(f)
        }
        val summary = conversation.summary()
        val existing = index.indexOfFirst { it.id == conversation.id }
        if (existing >= 0) index[existing] = summary else index.add(summary)
        persistIndex()
    }

    fun delete(id: String) {
        cache.remove(id)
        File(dir, "$id.json").delete()
        index.removeAll { it.id == id }
        persistIndex()
    }

    fun rename(id: String, title: String) {
        val conv = load(id) ?: return
        save(conv.copy(title = title, updatedAt = System.currentTimeMillis()))
    }

    fun clearCache() = cache.clear()
}

fun Conversation.summary(): ConversationSummary {
    val visible = messages.filter { !it.internal }
    val lastUser = visible.lastOrNull { it.role == com.atomind.chat.data.model.Role.USER }
    val lastAny = visible.lastOrNull()
    val preview = (lastUser?.text ?: lastAny?.text ?: "").replace('\n', ' ').take(120)
    return ConversationSummary(
        id = id,
        title = title.ifBlank { defaultTitle(this) },
        updatedAt = updatedAt,
        providerId = providerId,
        modelId = modelId,
        preview = preview,
        messageCount = messages.size,
        mode = mode,
        rpCardId = rpCardId
    )
}

fun defaultTitle(conversation: Conversation): String {
    val firstUser = conversation.messages.firstOrNull { it.role == com.atomind.chat.data.model.Role.USER }
    val raw = firstUser?.text?.trim()?.replace('\n', ' ').orEmpty()
    return limitTextHalfWidth(raw, 20)
}

/** Truncates text to a maximum of [maxUnits] half-width cells; CJK/full-width count as 2. */
fun limitTextHalfWidth(text: String, maxUnits: Int = 20): String {
    var units = 0
    val out = StringBuilder()
    for (ch in text) {
        val w = if (ch.code < 0x2E80) 1 else 2
        if (units + w > maxUnits) break
        out.append(ch)
        units += w
    }
    return out.toString()
}
