package com.atomind.chat.data.skills

import kotlinx.serialization.Serializable
import java.util.Locale
import java.util.UUID

/**
 * One installed agent skill. Mirrors the standard `SKILL.md` layout: YAML frontmatter holding
 * `name` + `description`, followed by a Markdown instruction body. Only [name] and [description]
 * are ever shown to the model up front; [content] is loaded on demand through the `skill` tool.
 */
@Serializable
data class SkillEntry(
    val id: String,
    val name: String,
    val description: String,
    val content: String,
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

/** Short, collision-resistant id for a newly created skill. */
fun newSkillId(): String = "sk" + UUID.randomUUID().toString().replace("-", "").take(8)

private const val FRONT_MATTER = "---"

/** Normalizes line endings and strips a leading UTF-8 BOM. */
private fun normalizeMarkdown(raw: String): String =
    raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')

/** Turns a file name such as `pdf-tools.md` into a readable fallback skill name. */
private fun fallbackNameFrom(fileName: String): String {
    val base = fileName.substringAfterLast('/').substringAfterLast('\\').trim()
    val withoutExt = if (base.endsWith(".md", ignoreCase = true)) base.dropLast(3) else base
    return withoutExt.trim()
}

/**
 * Parses a standard `SKILL.md` document into a [SkillEntry].
 *
 * - With YAML frontmatter (`---` ... `---`): `name` and `description` come from the frontmatter
 *   (plain, quoted, or `>` / `|` block scalars); the rest is the Markdown body.
 * - Without frontmatter: the name falls back to [fallbackName] (file name minus `.md`) and the
 *   description to the first meaningful line of the body.
 * - Returns null when the body is empty or no name can be determined.
 */
fun parseSkillMarkdown(raw: String, fallbackName: String): SkillEntry? {
    val text = normalizeMarkdown(raw)
    val lines = text.split('\n')

    var name = ""
    var description = ""
    var bodyStart = 0
    if (lines.firstOrNull()?.trim() == FRONT_MATTER) {
        var close = -1
        for (i in 1 until lines.size) {
            val t = lines[i].trim()
            if (t == FRONT_MATTER || t == "...") {
                close = i
                break
            }
        }
        if (close > 0) {
            val (n, d) = parseFrontMatter(lines.subList(1, close))
            name = n
            description = d
            bodyStart = close + 1
        }
    }

    val body = lines.subList(bodyStart.coerceAtMost(lines.size), lines.size).joinToString("\n").trim()
    if (body.isEmpty()) return null

    val resolvedName = name.trim().ifBlank { fallbackNameFrom(fallbackName) }.trim()
    if (resolvedName.isEmpty()) return null

    val resolvedDescription = description.trim().ifBlank { firstMeaningfulLine(body) }.take(400)

    return SkillEntry(
        id = newSkillId(),
        name = resolvedName.take(80),
        description = resolvedDescription,
        content = body,
        enabled = true
    )
}

/** Exports a [SkillEntry] back to a standard `SKILL.md` document. */
fun formatSkillMarkdown(skill: SkillEntry): String {
    val name = yamlScalar(skill.name.trim())
    val description = yamlScalar(skill.description.replace(Regex("\\s+"), " ").trim())
    return buildString {
        append(FRONT_MATTER).append('\n')
        append("name: ").append(name).append('\n')
        append("description: ").append(description).append('\n')
        append(FRONT_MATTER).append("\n\n")
        append(skill.content.trim()).append('\n')
    }
}

/** Parses `key: value` pairs (plus `>` / `|` block scalars) from YAML frontmatter lines. */
private fun parseFrontMatter(lines: List<String>): Pair<String, String> {
    var name = ""
    var description = ""
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val colon = line.indexOf(':')
        val isIndented = line.isNotEmpty() && (line[0] == ' ' || line[0] == '\t')
        if (colon <= 0 || isIndented) {
            i++
            continue
        }
        val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
        var value = line.substring(colon + 1).trim()
        i++
        val blockMarker = value.trimEnd('-', '+')
        if (blockMarker == ">" || blockMarker == "|") {
            val block = mutableListOf<String>()
            while (i < lines.size && (lines[i].isBlank() || lines[i].first().isWhitespace())) {
                block.add(lines[i].trim())
                i++
            }
            val joined = if (blockMarker == ">") {
                block.filter { it.isNotEmpty() }.joinToString(" ")
            } else {
                block.joinToString("\n")
            }
            value = joined.trim()
        } else {
            value = unquoteYaml(value)
        }
        when (key) {
            "name" -> name = value
            "description" -> description = value
        }
    }
    return name.trim() to description.trim()
}

/** Strips matching surrounding single/double quotes and unescapes `\"` / `\\`. */
private fun unquoteYaml(value: String): String {
    val v = value.trim()
    if (v.length >= 2 && v.first() == '"' && v.last() == '"') {
        return v.substring(1, v.length - 1)
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }
    if (v.length >= 2 && v.first() == '\'' && v.last() == '\'') {
        return v.substring(1, v.length - 1).replace("''", "'")
    }
    return v
}

/** First non-empty body line, with leading Markdown heading/list markers removed. */
private fun firstMeaningfulLine(body: String): String =
    body.lineSequence()
        .map { it.trim().trimStart('#', '>', '*', '-', ' ', '\t').trim() }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()
        .take(160)

/** Quotes a YAML scalar only when a plain value would be ambiguous. */
private fun yamlScalar(value: String): String {
    val needsQuote = value.isEmpty() ||
        value.first().isWhitespace() ||
        value.last().isWhitespace() ||
        value.startsWith("-") ||
        value.startsWith("?") ||
        value.any { it in ":#{}[],&*!|>'\"%@`" }
    if (!needsQuote) return value
    val escaped = value.replace("\\", "\\\\").replace("\"", "\\\"")
    return "\"" + escaped + "\""
}