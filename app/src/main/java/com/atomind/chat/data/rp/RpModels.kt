package com.atomind.chat.data.rp

import kotlinx.serialization.Serializable

/**
 * SillyTavern-compatible role-play data models (character card + lorebook / world info).
 *
 * Everything here is plain @Serializable so [RpStore] can persist it with [com.atomind.chat.data.net.Net.json].
 */
@Serializable
data class LoreEntry(
    val id: String,
    val name: String = "",
    val comment: String = "",
    val keys: List<String> = emptyList(),
    val secondaryKeys: List<String> = emptyList(),
    val content: String = "",
    val constant: Boolean = false,
    val selective: Boolean = false,
    val enabled: Boolean = true,
    val caseSensitive: Boolean = false,
    val useRegex: Boolean = false,
    val insertionOrder: Int = 100,
    val priority: Int = 100,
    val position: String = "before_char"
)

@Serializable
data class WorldBook(
    val id: String,
    val name: String,
    val description: String = "",
    val scanDepth: Int = 2,
    val tokenBudget: Int = 2048,
    val entries: List<LoreEntry> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class CharacterCard(
    val id: String,
    val name: String,
    val nickname: String = "",
    val description: String = "",
    val personality: String = "",
    val scenario: String = "",
    val firstMessage: String = "",
    val mesExample: String = "",
    val systemPrompt: String = "",
    val postHistoryInstructions: String = "",
    val alternateGreetings: List<String> = emptyList(),
    val creatorNotes: String = "",
    val creator: String = "",
    val tags: List<String> = emptyList(),
    val characterVersion: String = "",
    val avatarPath: String = "",
    val worldBookId: String? = null,
    val specVersion: String = "2.0",
    val updatedAt: Long = System.currentTimeMillis()
) {
    /**
     * Builds the role-play system prompt from the card's static sections only.
     *
     * Order: systemPrompt -> description -> personality -> scenario -> mesExample.
     * creatorNotes / tags / creator are authoring metadata and are deliberately excluded.
     * `{{char}}` / `<char>` / `<bot>` resolve to [nickname] when present, otherwise [name];
     * `{{user}}` / `<user>` resolve to [userNickname].
     */
    fun buildSystemPrompt(userNickname: String): String {
        val charName = nickname.trim().ifEmpty { name.trim() }
        val userName = userNickname.trim()
        val rpHeader = """[Roleplay Mode]
你当前处于虚构故事与角色扮演对话中，而不是常规 AI 助手。
请完全以角色「{{char}}」的身份、性格、语气和认知视角进行叙述与回应，不要跳出角色，不要以助手或百科口吻进行说教、解释网络梗、历史名词或现实概念。
当用户提到角色世界观之外的词语、玩笑或荒诞说法时，请用角色自身的性格和理解去自然反应、吐槽或反问。
所有回复只包含角色扮演的描写与对话本身。"""
        val raw = listOf(rpHeader, systemPrompt, description, personality, scenario, mesExample, postHistoryInstructions)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
        return substitutePlaceholders(raw, charName, userName)
    }
}

/**
 * Replaces the common SillyTavern placeholder spellings in [text].
 * Character placeholders: `{{char}}`, `<char>`, `<bot>`; user placeholders: `{{user}}`, `<user>`.
 */
internal fun substitutePlaceholders(text: String, charName: String, userName: String): String {
    var out = text
    if (charName.isNotEmpty()) {
        out = out.replace("{{char}}", charName)
            .replace("<char>", charName)
            .replace("<bot>", charName)
    }
    if (userName.isNotEmpty()) {
        out = out.replace("{{user}}", userName)
            .replace("<user>", userName)
    }
    return out
}
