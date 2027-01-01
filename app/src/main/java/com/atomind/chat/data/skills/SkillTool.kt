package com.atomind.chat.data.skills

import com.atomind.chat.data.provider.ToolSpec
import org.json.JSONObject
import java.util.Locale

/**
 * Model-facing `skill` tool: the model sees only a compact catalog of enabled skills
 * ([catalogPrompt]) and calls this tool to load one skill's full Markdown instructions on demand.
 * Keeping instructions out of the system prompt saves tokens and preserves the provider KV-cache
 * prefix, because enabling/disabling a skill only changes the catalog section.
 */
object SkillTool {
    const val TOOL_NAME = "skill"
    const val CATALOG_TAG = "<available_skills>"

    /**
     * Static one-line usage policy; safe to append next to [catalogPrompt] in the system prompt.
     * Mentions no skill names, so it never changes when the catalog does.
     */
    const val USAGE_PROMPT = "Skills (`$TOOL_NAME`): The <available_skills> list above contains only names and descriptions. " +
        "When a task clearly matches a listed skill, call the `$TOOL_NAME` tool with that skill's exact name " +
        "to load its complete instructions before acting. Do not guess a skill's steps from its description alone."

    val SPEC: ToolSpec = ToolSpec(
        name = TOOL_NAME,
        description = "Load the full Markdown instructions of an installed skill by name. " +
            "The system prompt lists available skills as a compact <available_skills> catalog " +
            "(name + description only); instructions are NOT loaded until you call this tool. " +
            "First scan the catalog, and whenever the current task matches a skill, call `$TOOL_NAME` " +
            "with the skill's exact name and then follow the returned instructions.",
        parametersJson = """{"type":"object","properties":{"name":{"type":"string","description":"Exact skill name from the <available_skills> catalog."}},"required":["name"]}"""
    )

    /** Escapes text for XML attribute values and element content. */
    private fun xmlEscape(text: String): String = buildString(text.length + 16) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    /**
     * Compact catalog XML containing ONLY enabled skills and only their name + description.
     * Skill bodies are never included. Returns an empty string when no skill is enabled.
     */
    fun catalogPrompt(skills: List<SkillEntry>): String {
        val enabled = skills.filter { it.enabled && it.name.isNotBlank() }
        if (enabled.isEmpty()) return ""
        return buildString {
            append(CATALOG_TAG).append('\n')
            enabled.forEach { skill ->
                val name = xmlEscape(skill.name.trim())
                val description = xmlEscape(skill.description.replace(Regex("\\s+"), " ").trim())
                append("<skill name=\"").append(name).append("\">").append(description).append("</skill>\n")
            }
            append("</available_skills>")
        }
    }

    /**
     * Executes a `skill` tool call. Matches [SkillEntry.name] case-insensitively among enabled
     * skills and returns the full Markdown body. On failure returns a clear error string listing
     * the available skill names so the model can retry with a valid one.
     */
    fun execute(argumentsJson: String, skills: List<SkillEntry>): String {
        val name = runCatching {
            JSONObject(argumentsJson).optString("name").trim()
        }.getOrDefault("")
        val enabled = skills.filter { it.enabled && it.name.isNotBlank() }
        if (name.isBlank()) {
            return "Error: missing required argument `name`. Available skills: ${availableNames(enabled)}"
        }
        val key = name.lowercase(Locale.ROOT)
        val match = enabled.firstOrNull { it.name.trim().lowercase(Locale.ROOT) == key }
        if (match == null) {
            return "Error: skill \"$name\" was not found or is disabled. Available skills: ${availableNames(enabled)}"
        }
        return match.content.trim()
    }

    private fun availableNames(skills: List<SkillEntry>): String =
        if (skills.isEmpty()) "(none)" else skills.joinToString(", ") { it.name.trim() }
}
