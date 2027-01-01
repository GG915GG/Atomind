package com.atomind.chat.ui.chat

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.atomind.chat.ui.theme.AtomindPalette

/**
 * Lightweight dual-theme syntax highlighter for chat code blocks.
 * Zero external dependencies, O(N) single-pass scanner, palette-harmonized for both
 * WARM (terracotta/sage/amber) and AURORA (violet/mint/sky/rose) themes.
 */
internal fun highlightCode(
    code: String,
    language: String,
    palette: AtomindPalette
): AnnotatedString {
    val lang = language.trim().lowercase()
    if (code.length > 24_000) return AnnotatedString(code)

    val isHashComment = lang in setOf("py", "python", "sh", "bash", "shell", "zsh", "yaml", "yml", "toml", "rb", "ruby", "r", "perl")
    val isSlashComment = lang !in setOf("yaml", "yml", "toml", "txt", "text", "plain", "md", "markdown")
    val isXmlLike = lang in setOf("xml", "html", "htm", "svg")
    val isSql = lang == "sql"
    val isJson = lang == "json" || lang == "jsonc"

    val keywords = when {
        lang in setOf("kt", "kotlin", "java", "scala") -> KOTLIN_JAVA_KW
        lang in setOf("js", "javascript", "ts", "typescript", "tsx", "jsx", "mjs") -> JS_TS_KW
        lang in setOf("py", "python") -> PY_KW
        lang in setOf("c", "cpp", "cc", "cxx", "h", "hpp", "rs", "rust", "go", "swift", "cs") -> SYSTEMS_KW
        lang in setOf("sh", "bash", "shell", "zsh") -> SHELL_KW
        isSql -> SQL_KW
        isJson -> JSON_KW
        else -> COMMON_KW
    }

    val kwStyle = SpanStyle(color = palette.codeKeyword, fontWeight = FontWeight.Medium)
    val strStyle = SpanStyle(color = palette.codeString)
    val numStyle = SpanStyle(color = palette.codeNumber)
    val cmtStyle = SpanStyle(color = palette.codeComment, fontStyle = FontStyle.Italic)
    val fnStyle = SpanStyle(color = palette.codeFunction)
    val typeStyle = SpanStyle(color = palette.codeType)

    return buildAnnotatedString {
        append(code)
        val n = code.length
        var i = 0
        while (i < n) {
            val ch = code[i]
            when {
                // Line comment //
                isSlashComment && ch == '/' && i + 1 < n && code[i + 1] == '/' -> {
                    val end = code.indexOf('\n', i).let { if (it < 0) n else it }
                    addStyle(cmtStyle, i, end)
                    i = end
                }
                // Block comment /* ... */
                isSlashComment && ch == '/' && i + 1 < n && code[i + 1] == '*' -> {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close < 0) n else close + 2
                    addStyle(cmtStyle, i, end)
                    i = end
                }
                // HTML/XML comment <!-- ... -->
                isXmlLike && ch == '<' && code.startsWith("<!--", i) -> {
                    val close = code.indexOf("-->", i + 4)
                    val end = if (close < 0) n else close + 3
                    addStyle(cmtStyle, i, end)
                    i = end
                }
                // SQL comment --
                isSql && ch == '-' && i + 1 < n && code[i + 1] == '-' -> {
                    val end = code.indexOf('\n', i).let { if (it < 0) n else it }
                    addStyle(cmtStyle, i, end)
                    i = end
                }
                // Hash comment #
                isHashComment && ch == '#' -> {
                    val end = code.indexOf('\n', i).let { if (it < 0) n else it }
                    addStyle(cmtStyle, i, end)
                    i = end
                }
                // String literals "...", '...', `...`
                ch == '"' || ch == '\'' || (ch == '`' && !isSql) -> {
                    val quote = ch
                    val start = i
                    // Triple-quoted strings for python/kotlin
                    if ((quote == '"' || quote == '\'') && i + 2 < n && code[i + 1] == quote && code[i + 2] == quote) {
                        val marker = "$quote$quote$quote"
                        val close = code.indexOf(marker, i + 3)
                        val end = if (close < 0) n else close + 3
                        addStyle(strStyle, start, end)
                        i = end
                    } else {
                        i++
                        while (i < n) {
                            val c = code[i]
                            if (c == '\\' && i + 1 < n) {
                                i += 2
                                continue
                            }
                            if (c == quote) {
                                i++
                                break
                            }
                            if (c == '\n' && quote != '`') break
                            i++
                        }
                        addStyle(strStyle, start, i)
                    }
                }
                // Annotation / decorator @Foo
                ch == '@' && i + 1 < n && code[i + 1].isLetter() -> {
                    val start = i
                    i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                    addStyle(typeStyle, start, i)
                }
                // Number literal
                ch.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit() && code[i - 1] != '_') -> {
                    val start = i
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '.' || code[i] == '_')) i++
                    addStyle(numStyle, start, i)
                }
                // Identifier / keyword / type / function call
                ch.isLetter() || ch == '_' -> {
                    val start = i
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                    val word = code.substring(start, i)
                    val cmpWord = if (isSql) word.lowercase() else word
                    var j = i
                    while (j < n && code[j] == ' ') j++
                    when {
                        cmpWord in keywords -> addStyle(kwStyle, start, i)
                        j < n && code[j] == '(' && !isJson -> addStyle(fnStyle, start, i)
                        !isJson && !isSql && word.first().isUpperCase() && word.any { it.isLowerCase() } -> addStyle(typeStyle, start, i)
                    }
                }
                else -> i++
            }
        }
    }
}

private val KOTLIN_JAVA_KW = setOf(
    "package", "import", "class", "interface", "object", "fun", "val", "var", "const",
    "if", "else", "when", "for", "while", "do", "return", "break", "continue", "throw",
    "try", "catch", "finally", "true", "false", "null", "this", "super", "is", "in", "as",
    "public", "private", "protected", "internal", "override", "abstract", "open", "final",
    "data", "sealed", "enum", "companion", "suspend", "inline", "lateinit", "by", "new",
    "void", "static", "extends", "implements", "boolean", "int", "long", "float", "double"
)

private val JS_TS_KW = setOf(
    "import", "export", "from", "default", "const", "let", "var", "function", "return",
    "if", "else", "switch", "case", "for", "while", "do", "break", "continue", "try",
    "catch", "finally", "throw", "async", "await", "class", "extends", "implements",
    "interface", "type", "enum", "new", "this", "super", "typeof", "instanceof",
    "true", "false", "null", "undefined", "void", "in", "of", "as", "readonly"
)

private val PY_KW = setOf(
    "def", "class", "return", "if", "elif", "else", "for", "while", "break", "continue",
    "import", "from", "as", "try", "except", "finally", "raise", "with", "pass", "yield",
    "lambda", "async", "await", "and", "or", "not", "in", "is", "None", "True", "False", "self"
)

private val SYSTEMS_KW = setOf(
    "fn", "func", "fun", "let", "mut", "const", "var", "struct", "enum", "trait", "impl",
    "class", "pub", "public", "private", "static", "return", "if", "else", "match", "switch",
    "for", "while", "loop", "break", "continue", "use", "import", "package", "mod", "async",
    "await", "true", "false", "null", "nil", "self", "this", "type", "defer", "go", "chan",
    "int", "float", "double", "bool", "char", "void", "auto", "template", "typename", "include"
)

private val SHELL_KW = setOf(
    "if", "then", "else", "elif", "fi", "for", "while", "do", "done", "case", "esac",
    "function", "return", "export", "local", "readonly", "exit", "echo", "cd", "in", "true", "false"
)

private val SQL_KW = setOf(
    "select", "from", "where", "join", "left", "right", "inner", "outer", "on", "as",
    "insert", "into", "values", "update", "set", "delete", "create", "table", "drop",
    "alter", "group", "by", "order", "asc", "desc", "limit", "offset", "and", "or",
    "not", "null", "is", "in", "like", "distinct", "count", "sum", "avg", "having", "union"
)

private val JSON_KW = setOf("true", "false", "null")

private val COMMON_KW = KOTLIN_JAVA_KW + JS_TS_KW + PY_KW