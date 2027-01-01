package com.atomind.chat.ui.chat

/**
 * Markdown model ported from DeepSeek's chat-demo (mdast + micromark-extension-llm-math semantics,
 * simplified for Kotlin):
 *  - fenced code wins over everything, inline code wins over math;
 *  - math text uses runs of `$` (single or more, equal closing run, greedy, no empty body),
 *    plus the LLM-friendly `\(...\)` and `\[...\]` forms;
 *  - backslash escapes survive literally;
 *  - soft line breaks are real line breaks (one visual line per source line);
 *  - `~~` is not strikethrough here (chat-demo renders the delimiters too).
 */
internal sealed interface MdBlock2 {
    data class Paragraph(val lines: List<String>) : MdBlock2
    data class Heading(val level: Int, val text: String) : MdBlock2
    data class Bullet(val text: String) : MdBlock2
    data class Numbered(val number: Int, val text: String) : MdBlock2
    data class Quote(val text: String) : MdBlock2
    data class Code(val language: String, val text: String) : MdBlock2
    data class Math(val latex: String) : MdBlock2
    data class Table(val header: List<String>, val rows: List<List<String>>) : MdBlock2
    data object Rule : MdBlock2
    data object Spacer : MdBlock2
}

internal sealed interface Inline2 {
    data class Text(val text: String) : Inline2
    data class Bold(val children: List<Inline2>) : Inline2
    data class Italic(val children: List<Inline2>) : Inline2
    data class CodeSpan(val code: String) : Inline2
    data class Link(val label: String, val url: String?) : Inline2
    data class Formula(val latex: String, val display: Boolean) : Inline2
    data object Break : Inline2
}

internal object Md2 {

    private val fenceStart = Regex("^\\s{0,3}(`{3,}|~{3,})(.*)$")
    private val heading = Regex("^\\s{0,3}(#{1,6})\\s+(.*?)\\s*#*\\s*$")
    private val hr = Regex("^\\s{0,3}((\\*\\s*){3,}|(-\\s*){3,}|(_\\s*){3,})$")
    private val quoteLine = Regex("^\\s{0,3}>\\s?(.*)$")
    private val bulletLine = Regex("^(\\s*)([-+*])\\s+(.*)$")
    private val numberedLine = Regex("^(\\s*)(\\d{1,9})[.)]\\s+(.*)$")
    private val flowMathOpen = Regex("^\\s{0,3}(\\\${2,})(.*)$")
    private val tableDivider = Regex("^\\s*\\|?(\\s*:?-{2,}:?\\s*\\|)+\\s*:?-{2,}:?\\s*\\|?\\s*$")

    /**
     * Parsed-AST LRU. LazyColumn disposes off-screen items, so scrolling back used to re-parse
     * every visible message; 24 finished replies is enough to make flings smooth without a
     * meaningful memory cost. Streaming snapshots are deliberately not cached (they change every
     * frame and the local `remember(shown)` already covers the live bubble).
     */
    private val astCache = object : LinkedHashMap<String, List<MdBlock2>>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<MdBlock2>>?
        ): Boolean = size > 24
    }

    fun parse(source: String, useCache: Boolean = true): List<MdBlock2> {
        if (useCache) {
            synchronized(astCache) { astCache[source]?.let { return it } }
        }
        val parsed = parseUncached(source)
        if (useCache) {
            synchronized(astCache) { astCache[source] = parsed }
        }
        return parsed
    }

    private fun parseUncached(source: String): List<MdBlock2> {
        val text = source.replace("\r\n", "\n").replace('\r', '\n')
        val lines = text.split('\n')
        val out = ArrayList<MdBlock2>()
        val paragraph = ArrayList<String>()
        var i = 0

        fun flushParagraph() {
            if (paragraph.isNotEmpty()) {
                out += MdBlock2.Paragraph(paragraph.toList())
                paragraph.clear()
            }
        }

        fun addSpacer() {
            flushParagraph()
            if (out.isNotEmpty() && out.last() != MdBlock2.Spacer) out += MdBlock2.Spacer
        }

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            // fenced code
            val fence = fenceStart.find(line)
            if (fence != null) {
                val marker = fence.groupValues[1]
                val ch = marker[0]
                val len = marker.length
                val info = fence.groupValues[2].trim()
                val close = Regex("^\\s{0,3}" + Regex.escape(ch.toString()) + "{" + len + ",}\\s*$")
                var j = i + 1
                val body = StringBuilder()
                var closed = false
                while (j < lines.size) {
                    if (close.matches(lines[j])) { closed = true; break }
                    body.append(lines[j]).append('\n')
                    j++
                }
                flushParagraph()
                if (closed) {
                    out += MdBlock2.Code(info.substringBefore(' '), body.toString().trimEnd('\n'))
                    i = j + 1
                } else {
                    // Unterminated fence: keep the source visible instead of eating the message.
                    out += MdBlock2.Paragraph(listOf(line.trimEnd()))
                    i++
                }
                continue
            }

            // $$ flow math
            val flowMath = flowMathOpen.find(line)
            if (flowMath != null && flowMath.groupValues[1].length >= 2) {
                val ticks = flowMath.groupValues[1].length
                val rest = flowMath.groupValues[2]
                val close = Regex("^\\s{0,3}\\$" + "{" + ticks + ",}\\s*$")
                val inlineTail = rest.trim()
                if (inlineTail.length > 2 && inlineTail.endsWith("$$")) {
                    flushParagraph()
                    out += MdBlock2.Math(inlineTail.removeSuffix("$$").trim())
                    i++
                    continue
                }
                val body = StringBuilder()
                if (rest.isNotBlank()) body.append(rest.trim()).append('\n')
                var j = i + 1
                var closed = false
                while (j < lines.size) {
                    if (close.matches(lines[j])) { closed = true; break }
                    body.append(lines[j]).append('\n')
                    j++
                }
                flushParagraph()
                if (closed) {
                    out += MdBlock2.Math(body.toString().trim())
                    i = j + 1
                } else {
                    out += MdBlock2.Paragraph(listOf(line.trimEnd()))
                    i++
                }
                continue
            }

            // \[ ... \] display math (llm-math extension)
            if (trimmed.startsWith("\\[")) {
                val body = StringBuilder()
                var j = i
                var first = true
                var closed = false
                while (j < lines.size) {
                    var cur = if (first) lines[j].substringAfter("\\[") else lines[j]
                    first = false
                    if (cur.contains("\\]")) {
                        body.append(cur.substringBefore("\\]"))
                        closed = true
                        j++
                        break
                    }
                    body.append(cur).append('\n')
                    j++
                }
                flushParagraph()
                if (closed) {
                    out += MdBlock2.Math(body.toString().trim())
                    i = j
                } else {
                    out += MdBlock2.Paragraph(listOf(line))
                    i++
                }
                continue
            }

            if (trimmed.isEmpty()) {
                addSpacer()
                i++
                continue
            }

            // GFM table
            if (line.contains('|') && i + 1 < lines.size && tableDivider.matches(lines[i + 1])) {
                val header = splitRow(line)
                val rows = ArrayList<List<String>>()
                var j = i + 2
                while (j < lines.size && lines[j].contains('|') && lines[j].isNotBlank()) {
                    rows += splitRow(lines[j])
                    j++
                }
                flushParagraph()
                out += MdBlock2.Table(header, rows)
                i = j
                continue
            }

            val headingMatch = heading.find(line)
            if (headingMatch != null) {
                flushParagraph()
                out += MdBlock2.Heading(
                    headingMatch.groupValues[1].length,
                    headingMatch.groupValues[2].trim()
                )
                i++
                continue
            }

            if (hr.matches(line)) {
                flushParagraph()
                out += MdBlock2.Rule
                i++
                continue
            }

            val quoteMatch = quoteLine.find(line)
            if (quoteMatch != null) {
                val body = StringBuilder(quoteMatch.groupValues[1])
                var j = i + 1
                while (j < lines.size) {
                    val next = quoteLine.find(lines[j]) ?: break
                    body.append('\n').append(next.groupValues[1])
                    j++
                }
                flushParagraph()
                out += MdBlock2.Quote(body.toString())
                i = j
                continue
            }

            val bulletMatch = bulletLine.find(line)
            if (bulletMatch != null) {
                val indent = bulletMatch.groupValues[1].length
                val body = StringBuilder(bulletMatch.groupValues[3])
                var j = i + 1
                while (j < lines.size) {
                    val raw = lines[j]
                    if (raw.isBlank()) break
                    val leading = raw.length - raw.trimStart().length
                    if (leading > indent || bulletLine.matches(raw) || numberedLine.matches(raw)) {
                        body.append('\n').append(raw.trim())
                        j++
                    } else break
                }
                flushParagraph()
                out += MdBlock2.Bullet(body.toString())
                i = j
                continue
            }

            val numberMatch = numberedLine.find(line)
            if (numberMatch != null) {
                val indent = numberMatch.groupValues[1].length
                val body = StringBuilder(numberMatch.groupValues[3])
                var j = i + 1
                while (j < lines.size) {
                    val raw = lines[j]
                    if (raw.isBlank()) break
                    val leading = raw.length - raw.trimStart().length
                    if (leading > indent) {
                        body.append('\n').append(raw.trim())
                        j++
                    } else break
                }
                flushParagraph()
                out += MdBlock2.Numbered(numberMatch.groupValues[2].toIntOrNull() ?: 1, body.toString())
                i = j
                continue
            }

            paragraph += line.trimEnd()
            i++
        }
        flushParagraph()
        return out
    }

    private fun splitRow(line: String): List<String> {
        var body = line.trim()
        if (body.startsWith("|")) body = body.substring(1)
        if (body.endsWith("|")) body = body.dropLast(1)
        return body.split('|').map { it.trim() }
    }

    // ----- inline -------------------------------------------------------------------------------

    fun inline(text: String): List<Inline2> = parseInline(text, 0, text.length)

    private fun isEscapable(c: Char): Boolean =
        c in "\\`*_{}[]()#+-.!$|>~<"

    private fun parseInline(s: String, start: Int, end: Int): List<Inline2> {
        val out = ArrayList<Inline2>()
        val buffer = StringBuilder()
        fun flush() {
            if (buffer.isNotEmpty()) {
                out += Inline2.Text(buffer.toString())
                buffer.clear()
            }
        }

        var i = start
        while (i < end) {
            val c = s[i]

            if (c == '\\' && i + 1 < end) {
                val next = s[i + 1]
                // \( ... \) and \[ ... \] are math in the LLM-friendly extension.
                if (next == '(') {
                    val close = findUnescaped(s, "\\)", i + 2, end)
                    if (close >= 0) {
                        flush()
                        out += Inline2.Formula(s.substring(i + 2, close).trim(), display = false)
                        i = close + 2
                        continue
                    }
                } else if (next == '[') {
                    val close = findUnescaped(s, "\\]", i + 2, end)
                    if (close >= 0) {
                        flush()
                        out += Inline2.Formula(s.substring(i + 2, close).trim(), display = true)
                        i = close + 2
                        continue
                    }
                } else if (isEscapable(next)) {
                    buffer.append(next)
                    i += 2
                    continue
                }
            }

            if (c == '`') {
                var run = 0
                while (i + run < end && s[i + run] == '`') run++
                val ticks = "`".repeat(run)
                val close = s.indexOf(ticks, i + run)
                if (close >= 0 && close + run <= end) {
                    flush()
                    val code = s.substring(i + run, close).replace('\n', ' ')
                    out += Inline2.CodeSpan(code)
                    i = close + run
                    continue
                }
                buffer.append(ticks)
                i += run
                continue
            }

            if (c == '$') {
                var run = 0
                while (i + run < end && s[i + run] == '$') run++
                val after = i + run
                val canOpen = after < end && !s[after].isWhitespace() && s[after] != '$'
                if (canOpen) {
                    val close = findClosingDollar(s, after, end, run)
                    if (close >= 0) {
                        var body = s.substring(after, close)
                        if (body.isNotBlank()) {
                            if (body.length >= 2 && body.first() == ' ' && body.last() == ' ' &&
                                body.any { it != ' ' }
                            ) {
                                body = body.substring(1, body.length - 1)
                            }
                            flush()
                            out += Inline2.Formula(body, display = run >= 2)
                            i = close + run
                            continue
                        }
                    }
                }
                buffer.append(s, i, i + run)
                i += run
                continue
            }

            if ((c == '*' || c == '_') && i + 1 < end && s[i + 1] == c) {
                val marker = "$c$c"
                val close = findUnescaped(s, marker, i + 2, end)
                if (close > i + 2) {
                    val inner = s.substring(i + 2, close)
                    if (inner.isNotBlank() && !inner.first().isWhitespace() && !inner.last().isWhitespace()) {
                        flush()
                        out += Inline2.Bold(parseInline(inner, 0, inner.length))
                        i = close + 2
                        continue
                    }
                }
                buffer.append(marker)
                i += 2
                continue
            }

            if (c == '*' || c == '_') {
                val close = findUnescaped(s, c.toString(), i + 1, end)
                if (close > i + 1) {
                    val inner = s.substring(i + 1, close)
                    if (inner.isNotBlank() && !inner.first().isWhitespace() && !inner.last().isWhitespace()) {
                        flush()
                        out += Inline2.Italic(parseInline(inner, 0, inner.length))
                        i = close + 1
                        continue
                    }
                }
                buffer.append(c)
                i++
                continue
            }

            if (c == '[') {
                val closeBracket = s.indexOf(']', i + 1)
                if (closeBracket in (i + 1) until end && closeBracket + 1 < end && s[closeBracket + 1] == '(') {
                    val closeParen = s.indexOf(')', closeBracket + 2)
                    if (closeParen in (closeBracket + 2) until end) {
                        flush()
                        val label = s.substring(i + 1, closeBracket)
                        val url = s.substring(closeBracket + 2, closeParen).trim().substringBefore(' ')
                        out += Inline2.Link(label, url)
                        i = closeParen + 1
                        continue
                    }
                }
            }

            if (c == '\n') {
                flush()
                out += Inline2.Break
                i++
                continue
            }

            buffer.append(c)
            i++
        }
        flush()
        return out
    }

    private fun findUnescaped(s: String, needle: String, from: Int, end: Int): Int {
        var i = from
        while (i <= end - needle.length) {
            if (s.startsWith(needle, i) && (i == 0 || s[i - 1] != '\\')) return i
            i++
        }
        return -1
    }

    /** Closing run must be the same length as the opening run and not part of a longer run. */
    private fun findClosingDollar(s: String, from: Int, end: Int, run: Int): Int {
        var i = from
        while (i < end) {
            if (s[i] == '$' && (i == 0 || s[i - 1] != '\\')) {
                var n = 0
                while (i + n < end && s[i + n] == '$') n++
                val afterOk = i + n >= end || s[i + n] != '$'
                if (n == run && afterOk && (i == 0 || s[i - 1] != '$')) return i
                i += n
            } else {
                i++
            }
        }
        return -1
    }
}
