package com.atomind.chat.data.store

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * Tolerant importer for chat transcripts exported from web clients.
 *
 * Supported shapes, in priority order:
 *  1. ChatGPT's `conversations.json` (array items with a `mapping` node graph).
 *  2. Atomind / generic JSON: `{"conversations":[{title, messages:[{role, content}]}]}`,
 *     `{"data":[...]}`, `{"chats":[...]}`, or a bare array of such objects.
 *  3. DeepSeek web export style objects, which come in several dialects: messages under
 *     `messages` / `chat_messages` / `history` / `conversation`, role under
 *     `role` / `sender` / `author`, text under `content` / `text` / `answer` / `query`.
 *  4. Plain text / Markdown transcripts with `User:` / `用户:` / `Assistant:` / `AI:` prefixes.
 *
 * Anything that cannot be understood yields an empty list; the caller reports that to the user
 * instead of creating half-empty chats.
 */
object ConversationImporter {

    data class ImportedMessage(val user: Boolean, val text: String)

    data class ImportedChat(val title: String, val messages: List<ImportedMessage>)

    /**
     * Entry point used by the file picker: web exports usually arrive as a ZIP archive
     * (ChatGPT's `conversations.json` sits inside one), but a bare JSON/text file works too.
     */
    fun parseFile(bytes: ByteArray, fallbackTitle: String = "Imported chat"): List<ImportedChat> {
        val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        return if (isZip) parseZip(bytes, fallbackTitle)
        else parse(String(bytes, Charsets.UTF_8), fallbackTitle)
    }

    private fun parseZip(bytes: ByteArray, fallbackTitle: String): List<ImportedChat> {
        val out = mutableListOf<ImportedChat>()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.lowercase()
                    // ChatGPT's export also ships ads.json / conversation_asset_file_names.json;
                    // they never contain transcripts, so skip them up front.
                    val junk = name.endsWith("ads.json") ||
                        name.endsWith("conversation_asset_file_names.json")
                    val wanted = !entry.isDirectory && !junk &&
                        (name.endsWith(".json") || name.endsWith(".txt") || name.endsWith(".md"))
                    if (wanted) {
                        val text = zip.readBytes().toString(Charsets.UTF_8)
                        if (text.isNotBlank() && text.length < 40_000_000) {
                            parse(text, fallbackTitle)
                                .filter { it.messages.isNotEmpty() }
                                .forEach { out.add(it) }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        return out
    }

    fun parse(raw: String, fallbackTitle: String = "Imported chat"): List<ImportedChat> {
        val text = raw.trim().removePrefix("\uFEFF")
        if (text.isEmpty()) return emptyList()
        val fromJson = runCatching { parseJson(text, fallbackTitle) }.getOrNull()
        val chats = fromJson.orEmpty().filter { it.messages.isNotEmpty() }
        if (chats.isNotEmpty()) return chats.map { it.normalized(fallbackTitle) }
        return listOfNotNull(parsePlainText(text, fallbackTitle)).filter { it.messages.isNotEmpty() }
    }

    // ------------------------------------------------------------------ JSON

    private fun parseJson(text: String, fallbackTitle: String): List<ImportedChat> {
        val root = JSONTokener(text).nextValue()
        return when (root) {
            is JSONArray -> root.objects().flatMap { parseRootObject(it, fallbackTitle) }
            is JSONObject -> parseRootObject(root, fallbackTitle).ifEmpty {
                // Some exports nest the payload one level deeper.
                listOf("conversations", "data", "chats", "chat_sessions", "items")
                    .mapNotNull { root.optJSONArray(it) }
                    .flatMap { arr -> arr.objects().flatMap { parseRootObject(it, fallbackTitle) } }
            }
            else -> emptyList()
        }
    }

    private fun parseRootObject(obj: JSONObject, fallbackTitle: String): List<ImportedChat> {
        // 1. ChatGPT node graph.
        if (obj.optJSONObject("mapping") != null) {
            chatGpt(obj, fallbackTitle)?.let { return listOf(it) }
        }
        // 2. Wrapper objects that contain a list of conversations.
        for (key in listOf("conversations", "data", "chats", "chat_sessions", "items")) {
            obj.optJSONArray(key)?.let { arr ->
                val chats = arr.objects().flatMap { parseRootObject(it, fallbackTitle) }
                if (chats.isNotEmpty()) return chats
            }
        }
        // 3. Objects that are conversations themselves.
        val direct = genericConversation(obj, fallbackTitle)
        if (direct != null && direct.messages.isNotEmpty()) return listOf(direct)
        // 4. Last resort: pull role/text pairs out of any nested array.
        val loose = looseMessages(obj)
        return if (loose.isEmpty()) emptyList() else listOf(ImportedChat(fallbackTitle, loose))
    }

    private fun chatGpt(root: JSONObject, fallbackTitle: String): ImportedChat? {
        val mapping = root.optJSONObject("mapping") ?: return null
        val order = mutableListOf<JSONObject>()
        val currentNode = root.optString("current_node").ifBlank { null }
        if (currentNode != null) {
            var id: String? = currentNode
            val guard = HashSet<String>()
            while (id != null && guard.add(id)) {
                val node = mapping.optJSONObject(id) ?: break
                order.add(node)
                id = node.optString("parent").ifBlank { null }
            }
            order.reverse()
        } else {
            order.addAll(mapping.keys().asSequence().mapNotNull { mapping.optJSONObject(it) }
                .sortedBy { it.optJSONObject("message")?.optDouble("create_time", 0.0) ?: 0.0 })
        }

        val messages = mutableListOf<ImportedMessage>()
        order.forEach { node ->
            val message = node.optJSONObject("message") ?: return@forEach
            val role = message.optJSONObject("author")?.optString("role").orEmpty()
            if (role == "system" || role == "tool") return@forEach
            val content = message.optJSONObject("content")
            val text = content?.optJSONArray("parts")?.strings()?.joinToString("\n").orEmpty()
                .ifBlank { content?.optString("text").orEmpty() }
            if (text.isBlank()) return@forEach
            messages.add(ImportedMessage(user = role == "user", text = text))
        }
        val title = root.optString("title").ifBlank { fallbackTitle }
        return ImportedChat(title, messages)
    }

    private fun genericConversation(obj: JSONObject, fallbackTitle: String): ImportedChat? {
        val title = firstString(obj, "title", "name", "subject", "chat_title", "topic")
            ?: fallbackTitle
        for (key in listOf("messages", "chat_messages", "history", "conversation", "turns", "items")) {
            val arr = obj.optJSONArray(key) ?: continue
            val messages = arr.objects().mapNotNull { messageOf(it) }
            if (messages.isNotEmpty()) return ImportedChat(title, messages)
        }
        return null
    }

    private fun messageOf(obj: JSONObject): ImportedMessage? {
        val role = firstString(obj, "role", "sender", "from") ?: obj.optJSONObject("author")?.optString("role")
        val user = when (role?.lowercase()) {
            "user", "human", "me", "我", "提问" -> true
            "assistant", "ai", "bot", "model", "deepseek", "gpt", "ai助手" -> false
            else -> return null
        }
        // DeepSeek's web export puts the visible text in `fragments` (REQUEST for the user,
        // RESPONSE / TEMPLATE_RESPONSE for the assistant) alongside THINK and tool fragments
        // that must not end up in the imported transcript.
        val text = (fragmentsText(obj, user).ifBlank { messageText(obj).orEmpty() }).trim()
        if (text.isEmpty()) return null
        return ImportedMessage(user, text)
    }

    private fun fragmentsText(obj: JSONObject, user: Boolean): String {
        val fragments = obj.optJSONArray("fragments") ?: return ""
        val wanted = if (user) setOf("REQUEST") else setOf("RESPONSE", "TEMPLATE_RESPONSE")
        val parts = mutableListOf<String>()
        for (i in 0 until fragments.length()) {
            val fragment = fragments.optJSONObject(i) ?: continue
            if (fragment.optString("type").uppercase() !in wanted) continue
            val content = fragment.optString("content")
            if (content.isNotBlank()) parts.add(content)
        }
        return parts.joinToString("\n\n")
    }

    private fun messageText(obj: JSONObject): String? {
        firstString(obj, "content", "text", "message", "answer", "query", "value", "prompt")?.let { return it }
        obj.optJSONArray("parts")?.strings()?.joinToString("\n")?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    private fun looseMessages(obj: JSONObject): List<ImportedMessage> =
        collectMessages(obj.optJSONArray("messages") ?: obj.optJSONArray("history")
            ?: obj.optJSONArray("chat_messages"))

    private fun collectMessages(array: JSONArray?): List<ImportedMessage> {
        if (array == null) return emptyList()
        val out = mutableListOf<ImportedMessage>()
        for (i in 0 until array.length()) {
            when (val item = array.opt(i)) {
                is JSONObject -> messageOf(item)?.let { out.add(it) }
                is JSONArray -> out.addAll(collectMessages(item))
            }
        }
        return out
    }

    // -------------------------------------------------------------- plain text

    private fun parsePlainText(text: String, fallbackTitle: String): ImportedChat? {
        val messages = mutableListOf<ImportedMessage>()
        var currentUser: Boolean? = null
        val buffer = StringBuilder()

        fun flush() {
            val body = buffer.toString().trim()
            if (body.isNotEmpty() && currentUser != null) {
                messages.add(ImportedMessage(currentUser!!, body))
            }
            buffer.clear()
        }

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trimEnd()
            val speaker = speakerOf(line)
            if (speaker != null) {
                flush()
                currentUser = speaker
            } else {
                buffer.appendLine(line)
            }
        }
        flush()
        if (messages.isEmpty()) return null
        return ImportedChat(fallbackTitle, messages)
    }

    /** Recognises `User: hi`, `**Assistant:** hi`, `用户：嗨`, `DeepSeek: ...` and similar prefixes. */
    private fun speakerOf(line: String): Boolean? {
        val cleaned = line.trimStart().removePrefix("#").trimStart()
            .replace(Regex("^\\*\\*(.+?)\\*\\*\\s*[:：]?"), "$1")
        val match = Regex("^([\\p{L}\\p{N} _\\-]{1,24})\\s*[:：]\\s*(.*)$").find(cleaned) ?: return null
        val label = match.groupValues[1].trim().lowercase()
        return when (label) {
            "user", "you", "human", "me", "我", "用户", "你" -> true
            "assistant", "ai", "bot", "model", "deepseek", "gpt", "chatgpt", "助手", "ai助手" -> false
            else -> null
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun ImportedChat.normalized(fallbackTitle: String): ImportedChat {
        val merged = mutableListOf<ImportedMessage>()
        messages.forEach { message ->
            if (message.text.isBlank()) return@forEach
            val last = merged.lastOrNull()
            if (last != null && last.user == message.user) {
                merged[merged.lastIndex] = last.copy(text = last.text + "\n\n" + message.text)
            } else {
                merged.add(message)
            }
        }
        val firstUser = merged.firstOrNull { it.user }?.text?.lineSequence()?.firstOrNull()?.trim()
        val title = title.ifBlank { firstUser?.take(48) ?: fallbackTitle }
        return ImportedChat(title, merged)
    }

    private fun firstString(obj: JSONObject, vararg keys: String): String? {
        keys.forEach { key ->
            if (!obj.has(key)) return@forEach
            when (val value = obj.opt(key)) {
                is String -> if (value.isNotBlank()) return value
                is JSONObject -> value.optString("text").takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return null
    }

    private fun JSONArray.objects(): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        for (i in 0 until length()) optJSONObject(i)?.let { out.add(it) }
        return out
    }

    private fun JSONArray.strings(): List<String> {
        val out = mutableListOf<String>()
        for (i in 0 until length()) {
            when (val item = opt(i)) {
                is String -> out.add(item)
                is JSONObject -> item.optString("text").takeIf { it.isNotBlank() }?.let { out.add(it) }
            }
        }
        return out
    }
}
