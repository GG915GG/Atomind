package com.atomind.chat.data.translate

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import java.util.UUID

@Serializable
data class TranslateLanguage(
    val code: String,
    val nameZh: String,
    val nameEn: String,
    val nameNative: String
) {
    /** Display name tuned to the active app/system locale. */
    fun displayName(locale: Locale = Locale.getDefault()): String {
        return when (locale.language.lowercase(Locale.ROOT)) {
            "zh" -> nameZh
            "ja" -> if (code == "ja") nameNative else nameEn
            else -> nameEn
        }
    }

    /** Secondary subtitle shown inside the language picker sheet. */
    fun secondaryName(locale: Locale = Locale.getDefault()): String {
        val primary = displayName(locale)
        return when {
            !nameNative.equals(primary, ignoreCase = true) -> nameNative
            !nameEn.equals(primary, ignoreCase = true) -> nameEn
            else -> ""
        }
    }

    fun matchesQuery(query: String): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return true
        return code.lowercase(Locale.ROOT).contains(q) ||
            nameZh.lowercase(Locale.ROOT).contains(q) ||
            nameEn.lowercase(Locale.ROOT).contains(q) ||
            nameNative.lowercase(Locale.ROOT).contains(q)
    }

    val isAuto: Boolean get() = code == AUTO_CODE

    companion object {
        const val AUTO_CODE = "auto"

        val AUTO = TranslateLanguage(
            code = AUTO_CODE,
            nameZh = "自动检测",
            nameEn = "Detect language",
            nameNative = "Auto"
        )

        val ZH_CN = TranslateLanguage("zh-CN", "中文（简体）", "Chinese (Simplified)", "简体中文")
        val ZH_TW = TranslateLanguage("zh-TW", "中文（繁体）", "Chinese (Traditional)", "繁體中文")
        val EN = TranslateLanguage("en", "英语", "English", "English")
        val JA = TranslateLanguage("ja", "日语", "Japanese", "日本語")
        val KO = TranslateLanguage("ko", "韩语", "Korean", "한국어")
        val FR = TranslateLanguage("fr", "法语", "French", "Français")
        val DE = TranslateLanguage("de", "德语", "German", "Deutsch")
        val ES = TranslateLanguage("es", "西班牙语", "Spanish", "Español")
        val RU = TranslateLanguage("ru", "俄语", "Russian", "Русский")
        val PT = TranslateLanguage("pt", "葡萄牙语", "Portuguese", "Português")
        val IT = TranslateLanguage("it", "意大利语", "Italian", "Italiano")
        val AR = TranslateLanguage("ar", "阿拉伯语", "Arabic", "العربية")
        val HI = TranslateLanguage("hi", "印地语", "Hindi", "हिन्दी")
        val TH = TranslateLanguage("th", "泰语", "Thai", "ไทย")
        val VI = TranslateLanguage("vi", "越南语", "Vietnamese", "Tiếng Việt")
        val ID = TranslateLanguage("id", "印度尼西亚语", "Indonesian", "Bahasa Indonesia")
        val MS = TranslateLanguage("ms", "马来语", "Malay", "Bahasa Melayu")
        val NL = TranslateLanguage("nl", "荷兰语", "Dutch", "Nederlands")
        val PL = TranslateLanguage("pl", "波兰语", "Polish", "Polski")
        val TR = TranslateLanguage("tr", "土耳其语", "Turkish", "Türkçe")
        val UK = TranslateLanguage("uk", "乌克兰语", "Ukrainian", "Українська")
        val SV = TranslateLanguage("sv", "瑞典语", "Swedish", "Svenska")
        val EL = TranslateLanguage("el", "希腊语", "Greek", "Ελληνικά")
        val CS = TranslateLanguage("cs", "捷克语", "Czech", "Čeština")

        val ALL: List<TranslateLanguage> = listOf(
            AUTO,
            ZH_CN,
            ZH_TW,
            EN,
            JA,
            KO,
            FR,
            DE,
            ES,
            RU,
            PT,
            IT,
            AR,
            HI,
            TH,
            VI,
            ID,
            MS,
            NL,
            PL,
            TR,
            UK,
            SV,
            EL,
            CS
        )

        val TARGETS: List<TranslateLanguage> = ALL.filterNot { it.isAuto }

        fun findByCode(code: String): TranslateLanguage? =
            ALL.firstOrNull { it.code.equals(code, ignoreCase = true) }
    }
}

@Serializable
data class SavedPhrase(
    val id: String,
    val sourceText: String,
    val translatedText: String,
    val sourceLang: String,
    val targetLang: String,
    val createdAt: Long = System.currentTimeMillis()
)

/** Thread-safe JSON-file phrasebook stored at `<filesDir>/translate_phrasebook.json`. */
class TranslatePhrasebook(private val filesDir: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    private val file: File
        get() = File(filesDir, FILE_NAME)

    private val lock = Any()
    private var cache: MutableList<SavedPhrase>? = null

    fun list(): List<SavedPhrase> = synchronized(lock) {
        ensureLoaded().sortedByDescending { it.createdAt }
    }

    fun add(
        sourceText: String,
        translatedText: String,
        sourceLang: String,
        targetLang: String
    ): SavedPhrase = synchronized(lock) {
        val src = sourceText.trim()
        val dst = translatedText.trim()
        val items = ensureLoaded()
        val existing = items.firstOrNull {
            it.sourceText == src && it.targetLang.equals(targetLang, ignoreCase = true)
        }
        if (existing != null) {
            val updated = existing.copy(
                translatedText = dst,
                sourceLang = sourceLang,
                createdAt = System.currentTimeMillis()
            )
            items.removeAll { it.id == existing.id }
            items.add(0, updated)
            persist(items)
            return updated
        }
        val entry = SavedPhrase(
            id = UUID.randomUUID().toString(),
            sourceText = src,
            translatedText = dst,
            sourceLang = sourceLang,
            targetLang = targetLang,
            createdAt = System.currentTimeMillis()
        )
        items.add(0, entry)
        persist(items)
        entry
    }

    fun remove(id: String): Boolean = synchronized(lock) {
        val items = ensureLoaded()
        val removed = items.removeAll { it.id == id }
        if (removed) persist(items)
        removed
    }

    fun removeMatching(sourceText: String, targetLang: String): Boolean = synchronized(lock) {
        val src = sourceText.trim()
        val items = ensureLoaded()
        val removed = items.removeAll {
            it.sourceText == src && it.targetLang.equals(targetLang, ignoreCase = true)
        }
        if (removed) persist(items)
        removed
    }

    fun isSaved(sourceText: String, targetLang: String): Boolean = synchronized(lock) {
        val src = sourceText.trim()
        if (src.isEmpty()) return false
        ensureLoaded().any {
            it.sourceText == src && it.targetLang.equals(targetLang, ignoreCase = true)
        }
    }

    fun refresh(): List<SavedPhrase> = synchronized(lock) {
        cache = null
        ensureLoaded().sortedByDescending { it.createdAt }
    }

    private fun ensureLoaded(): MutableList<SavedPhrase> {
        cache?.let { return it }
        val loaded = runCatching {
            if (!file.exists()) return@runCatching mutableListOf<SavedPhrase>()
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) mutableListOf() else json.decodeFromString<List<SavedPhrase>>(raw).toMutableList()
        }.getOrElse { mutableListOf() }
        cache = loaded
        return loaded
    }

    private fun persist(items: List<SavedPhrase>) {
        runCatching {
            if (!filesDir.exists()) filesDir.mkdirs()
            val tmp = File(filesDir, "$FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(items), Charsets.UTF_8)
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(items), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        private const val FILE_NAME = "translate_phrasebook.json"
    }
}
