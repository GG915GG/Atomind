package com.atomind.chat.data.rp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.util.Base64
import java.util.UUID

/** A parsed character card plus its embedded world book and PNG avatar bytes. */
data class ParsedCard(
    val card: CharacterCard,
    val embeddedBook: WorldBook?,
    val avatarBytes: ByteArray?
)

/**
 * Zero-dependency parser for SillyTavern character cards (V1 / V2 / V3, PNG or JSON) and world
 * books (both the character-book array form and the standalone ST object form).
 */
object TavernCardParser {

    /** Hard cap on PNG input so a hostile file cannot exhaust memory. */
    const val MAX_PNG_BYTES: Int = 20 * 1024 * 1024

    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )

    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    /**
     * Parses a .png character card (tEXt `ccv3` / `chara` chunk) or a .json card.
     */
    fun parseFromBytes(bytes: ByteArray, fileName: String = ""): Result<ParsedCard> = runCatching {
        val looksPng = isPng(bytes)
        if (looksPng) parsePng(bytes, fileName) else parseJsonCard(bytes, fileName)
    }

    private fun isPng(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        for (i in 0 until 8) if (bytes[i] != PNG_SIGNATURE[i]) return false
        return true
    }

    private fun parsePng(bytes: ByteArray, fileName: String): ParsedCard {
        require(bytes.size <= MAX_PNG_BYTES) { "PNG too large (max 20MB)" }
        require(isPng(bytes)) { "Not a PNG file" }

        val chunks = readTextChunks(bytes)
        val payloadBase64 = chunks["ccv3"] ?: chunks["chara"]
            ?: throw IllegalArgumentException("No ccv3/chara metadata in PNG")
        val jsonText = decodeBase64Text(payloadBase64)
        val card = parseJsonCard(jsonText.toByteArray(Charsets.UTF_8), fileName, pngBytes = bytes)
        return card
    }

    /** Reads `tEXt` chunks and returns keyword -> text for the metadata keywords we care about. */
    private fun readTextChunks(bytes: ByteArray): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var pos = 8
        while (pos + 12 <= bytes.size) {
            val length = readIntBe(bytes, pos)
            if (length < 0 || pos + 12 + length > bytes.size) break
            val type = String(bytes, pos + 4, 4, Charsets.ISO_8859_1)
            val dataStart = pos + 8
            val dataEnd = dataStart + length
            if (type == "tEXt") {
                var zero = -1
                for (i in dataStart until dataEnd) {
                    if (bytes[i].toInt() == 0) { zero = i; break }
                }
                if (zero > dataStart) {
                    val keyword = String(bytes, dataStart, zero - dataStart, Charsets.ISO_8859_1)
                    if (keyword == "ccv3" || keyword == "chara") {
                        val value = String(bytes, zero + 1, dataEnd - zero - 1, Charsets.UTF_8)
                        result[keyword] = value
                    }
                }
            }
            if (type == "IEND") break
            pos = dataEnd + 4 // skip CRC
        }
        return result
    }

    private fun readIntBe(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun decodeBase64Text(raw: String): String {
        val cleaned = raw.trim()
        val decoded = try {
            Base64.getDecoder().decode(cleaned)
        } catch (_: Exception) {
            try {
                Base64.getMimeDecoder().decode(cleaned)
            } catch (_: Exception) {
                Base64.getUrlDecoder().decode(cleaned)
            }
        }
        return String(decoded, Charsets.UTF_8)
    }

    private fun parseJsonCard(bytes: ByteArray, fileName: String, pngBytes: ByteArray? = null): ParsedCard {
        val text = String(bytes, Charsets.UTF_8).trim()
        require(text.isNotEmpty()) { "Empty card file" }
        val root = json.parseToJsonElement(text) as? JsonObject
            ?: throw IllegalArgumentException("Card JSON is not an object")
        return parseJsonCard(root, fileName, pngBytes)
    }

    private fun parseJsonCard(root: JsonObject, fileName: String, pngBytes: ByteArray?): ParsedCard {
        val spec = root.str("spec").orEmpty()
        val data: JsonObject = when {
            spec == "chara_card_v2" || spec == "chara_card_v3" ->
                (root["data"] as? JsonObject) ?: root
            root["data"] is JsonObject -> root["data"] as JsonObject
            else -> root // V1 flat card
        }

        val name = data.str("name").orEmpty().ifBlank { data.str("char_name").orEmpty() }
            .ifBlank { fileNameWithoutExt(fileName) }
        val specVersion = when {
            spec == "chara_card_v3" -> "3.0"
            spec == "chara_card_v2" -> "2.0"
            else -> data.str("spec_version").orEmpty().ifBlank { "1.0" }
        }

        val card = CharacterCard(
            id = UUID.randomUUID().toString(),
            name = name,
            nickname = data.str("nickname").orEmpty(),
            description = data.str("description").orEmpty(),
            personality = data.str("personality").orEmpty(),
            scenario = data.str("scenario").orEmpty(),
            firstMessage = data.str("first_mes").orEmpty().ifBlank { data.str("first_message").orEmpty() },
            mesExample = data.str("mes_example").orEmpty(),
            systemPrompt = data.str("system_prompt").orEmpty(),
            postHistoryInstructions = data.str("post_history_instructions").orEmpty(),
            alternateGreetings = data.strList("alternate_greetings"),
            creatorNotes = data.str("creator_notes").orEmpty(),
            creator = data.str("creator").orEmpty(),
            tags = data.strList("tags"),
            characterVersion = data.str("character_version").orEmpty(),
            specVersion = specVersion
        )

        val bookObj = data["character_book"] as? JsonObject ?: root["character_book"] as? JsonObject
        val embeddedBook = bookObj?.let {
            val parsed = parseWorldBookObject(it, "${card.name} 世界书")
            if (parsed.entries.isEmpty()) null else parsed
        }
        val avatar = pngBytes
        return ParsedCard(card, embeddedBook, avatar)
    }

    private fun fileNameWithoutExt(fileName: String): String {
        if (fileName.isBlank()) return "角色卡"
        val base = fileName.substringAfterLast('/').substringAfterLast('\\')
        return base.substringBeforeLast('.', base).ifBlank { "角色卡" }
    }

    /**
     * Parses a standalone world book JSON (camelCase ST object form, snake_case array form, or
     * a wrapper containing `character_book` / `entries`).
     */
    fun parseWorldBook(jsonText: String, fallbackName: String): Result<WorldBook> = runCatching {
        val trimmed = jsonText.trim()
        require(trimmed.isNotEmpty()) { "Empty world book JSON" }
        val root = json.parseToJsonElement(trimmed) as? JsonObject
            ?: throw IllegalArgumentException("World book JSON is not an object")
        val bookObj = (root["character_book"] as? JsonObject) ?: root
        parseWorldBookObject(bookObj, fallbackName)
    }

    /** Parses a world book already normalized to a JsonObject (no name fallback). */
    fun parseWorldBookObject(obj: JsonObject, fallbackName: String): WorldBook {
        val name = obj.str("name").orEmpty().ifBlank { fallbackName }
        val description = obj.str("description").orEmpty()
        val scanDepth = obj.int("scan_depth") ?: obj.int("scanDepth") ?: 2
        val tokenBudget = obj.int("token_budget") ?: obj.int("tokenBudget") ?: 2048

        val entries: List<LoreEntry> = when (val e = obj["entries"]) {
            is JsonArray -> e.mapIndexed { index, el ->
                (el as? JsonObject)?.let { parseEntry(it, "entry_$index") }
                    ?: LoreEntry(id = "entry_$index")
            }
            is JsonObject -> e.entries.map { (key, value) ->
                (value as? JsonObject)?.let { parseEntry(it, key) }
                    ?: LoreEntry(id = key)
                }
            else -> emptyList()
        }
        return WorldBook(
            id = obj.str("id").orEmpty().ifBlank { UUID.randomUUID().toString() },
            name = name,
            description = description,
            scanDepth = scanDepth,
            tokenBudget = tokenBudget,
            entries = entries
        )
    }

    /** Returns true when the JSON root carries a world-book shape (has `entries` or `character_book`). */
    fun looksLikeWorldBook(jsonText: String): Boolean = try {
        val root = json.parseToJsonElement(jsonText.trim()) as? JsonObject ?: return false
        val obj = (root["character_book"] as? JsonObject) ?: root
        obj["entries"] is JsonArray || obj["entries"] is JsonObject
    } catch (_: Exception) {
        false
    }

    private fun parseEntry(obj: JsonObject, fallbackId: String): LoreEntry {
        val id = obj.str("id").orEmpty().ifBlank { fallbackId }
        val keys = firstNonEmptyList(obj, listOf("keys", "key"))
        val secondaryKeys = firstNonEmptyList(obj, listOf("secondary_keys", "keysecondary"))
        val constant = obj.bool("constant") ?: false
        val selective = obj.bool("selective") ?: false
        // ST object form uses `disable` (inverted); card array form uses `enabled`.
        val enabled = when {
            obj.containsKey("enabled") -> obj.bool("enabled") ?: true
            obj.containsKey("disable") -> !(obj.bool("disable") ?: false)
            else -> true
        }
        val caseSensitive = obj.bool("case_sensitive") ?: obj.bool("caseSensitive") ?: false
        val useRegex = obj.bool("use_regex") ?: obj.bool("useRegex") ?: false
        val insertionOrder = obj.int("insertion_order") ?: obj.int("order") ?: 100
        val priority = obj.int("priority") ?: 100
        val rawPosition = obj.str("position").orEmpty()
        val position = when (rawPosition) {
            "", "0" -> "before_char"
            "1" -> "after_char"
            else -> rawPosition
        }
        val comment = obj.str("comment").orEmpty()
        val entryName = obj.str("name").orEmpty()
        val content = obj.str("content").orEmpty()
        return LoreEntry(
            id = id,
            name = entryName,
            comment = comment,
            keys = keys,
            secondaryKeys = secondaryKeys,
            content = content,
            constant = constant,
            selective = selective,
            enabled = enabled,
            caseSensitive = caseSensitive,
            useRegex = useRegex,
            insertionOrder = insertionOrder,
            priority = priority,
            position = position
        )
    }

    private fun firstNonEmptyList(obj: JsonObject, keys: List<String>): List<String> {
        for (k in keys) {
            val el = obj[k] ?: continue
            val list = el.toStringList()
            if (list.isNotEmpty()) return list
        }
        return emptyList()
    }

    private fun JsonObject.str(key: String): String? = when (val el = this[key]) {
        null -> null
        is JsonPrimitive -> el.contentOrNullSafe()
        else -> null
    }

    private fun JsonObject.int(key: String): Int? = when (val el = this[key]) {
        is JsonPrimitive -> el.content.toIntOrNull() ?: el.content.toDoubleOrNull()?.toInt()
        else -> null
    }

    private fun JsonObject.bool(key: String): Boolean? = when (val el = this[key]) {
        is JsonPrimitive -> el.booleanOrNull ?: el.content.toBooleanStrictOrNull()
        else -> null
    }

    private fun JsonObject.strList(key: String): List<String> = this[key].toStringList()

    private fun JsonElement?.toStringList(): List<String> = when (this) {
        null -> emptyList()
        is JsonArray -> this.flatMap { el ->
            (el as? JsonPrimitive)?.contentOrNullSafe()?.let { splitKeywords(it) } ?: emptyList()
        }.distinct()
        is JsonPrimitive -> contentOrNullSafe()?.let { splitKeywords(it) } ?: emptyList()
        else -> emptyList()
    }

    private fun splitKeywords(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        // Keep regex literals intact (e.g. /foo|bar/i).
        if (trimmed.startsWith("/") && trimmed.lastIndexOf("/") > 0) return listOf(trimmed)
        return trimmed.split(',', '，')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    private fun JsonPrimitive.contentOrNullSafe(): String? =
        if (this is kotlinx.serialization.json.JsonNull) null else content
}
