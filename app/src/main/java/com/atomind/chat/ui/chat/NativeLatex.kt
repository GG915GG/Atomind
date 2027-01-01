package com.atomind.chat.ui.chat

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import ru.noties.jlatexmath.JLatexMathDrawable

/** Selects the math renderer at runtime so both paths can be compared on device. */
internal val LocalMathRenderer = compositionLocalOf { "native" }

private const val MATH_URL_TAG = "MATH_URL"
private val mathUrlRegex = Regex("(https?://[^\\s<>()\\[\\]]+|www\\.[^\\s<>()\\[\\]]+)")

internal fun latexBitmap(latex: String, textPx: Float, argb: Int): Bitmap? = runCatching {
    val drawable = JLatexMathDrawable.builder(latex)
        .textSize(textPx)
        .color(argb)
        .padding((textPx * 0.10f).toInt().coerceAtLeast(1))
        .build()
    val w = drawable.intrinsicWidth.coerceAtLeast(1)
    val h = drawable.intrinsicHeight.coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    drawable.setBounds(0, 0, w, h)
    drawable.draw(Canvas(bitmap))
    bitmap
}.getOrNull()

/**
 * Offline LaTeX rendering without a WebView: jlatexmath turns each formula into a bitmap that is
 * placed inline with the surrounding text. Layout is synchronous, so blocks never jump after a
 * measurement arrives.
 */
@Composable
internal fun NativeLatexMessage(text: String, color: Color, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val basePx = with(density) { MaterialTheme.typography.bodyLarge.fontSize.toPx() }
    val lines = remember(text) { text.trimEnd().split('\n') }
    Column(modifier.fillMaxWidth()) {
        lines.forEach { line ->
            if (line.isBlank()) {
                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
            } else {
                NativeLine(line, color, basePx)
            }
        }
    }
}

@Composable
private fun NativeLine(line: String, color: Color, basePx: Float) {
    val parts = remember(line) { splitMath(line) }
    if (parts.none { it is MathPart.Formula }) {
        Text(
            text = mathInline(line, color, color),
            style = MaterialTheme.typography.bodyLarge,
            color = color
        )
        return
    }
    // A line that is only a display formula is centred like a block equation.
    val onlyDisplay = parts.singleOrNull() as? MathPart.Formula
    if (onlyDisplay != null && onlyDisplay.display) {
        CenteredFormula(onlyDisplay.latex, color, basePx * 1.1f)
        return
    }
    val inlineContent = linkedMapOf<String, InlineTextContent>()
    val annotated = buildAnnotatedString {
        var counter = 0
        parts.forEach { part ->
            when (part) {
                is MathPart.Text -> append(mathInline(part.text, color, color))
                is MathPart.Formula -> {
                    val bitmap = latexBitmap(part.latex, basePx, color.toArgb())
                    if (bitmap == null) {
                        append(part.latex)
                    } else {
                        val id = "f${counter++}"
                        appendInlineContent(id, part.latex)
                        inlineContent[id] = InlineTextContent(
                            Placeholder(
                                width = (bitmap.width / basePx).em,
                                height = (bitmap.height / basePx).em,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.TextBottom
                            )
                        ) {
                            Image(bitmap.asImageBitmap(), contentDescription = part.latex)
                        }
                    }
                }
            }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge,
        color = color,
        inlineContent = inlineContent
    )
}

@Composable
internal fun MathDisplayFormula(latex: String, color: Color, scale: Float = 1.1f) {
    val density = LocalDensity.current
    val basePx = with(density) { MaterialTheme.typography.bodyLarge.fontSize.toPx() }
    CenteredFormula(latex, color, basePx * scale)
}

@Composable
private fun CenteredFormula(latex: String, color: Color, textPx: Float) {
    val density = LocalDensity.current
    val bitmap = remember(latex, color, textPx) { latexBitmap(latex, textPx, color.toArgb()) } ?: return
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = latex,
            modifier = Modifier.height(with(density) { bitmap.height.toDp() })
        )
    }
}

/** Inline markdown (bold / italic / code / links) for a text run inside a math message. */
private fun mathInline(text: String, baseColor: Color, linkColor: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        val rest = text.substring(i)
        when {
            rest.startsWith("**") -> {
                val end = text.indexOf("**", i + 2)
                if (end < 0) { append(rest); i = text.length }
                else {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(i + 2, end)) }
                    i = end + 2
                }
            }
            rest.startsWith("`") -> {
                val end = text.indexOf('`', i + 1)
                if (end < 0) { append(rest); i = text.length }
                else {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = baseColor.copy(alpha = 0.06f)
                        )
                    ) { append(text.substring(i + 1, end)) }
                    i = end + 1
                }
            }
            rest.startsWith("*") && rest.length > 1 -> {
                val end = text.indexOf('*', i + 1)
                if (end < 0) { append(rest); i = text.length }
                else {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(text.substring(i + 1, end)) }
                    i = end + 1
                }
            }
            else -> { append(text[i]); i++ }
        }
    }
    mathUrlRegex.findAll(text).forEach { match ->
        addStyle(
            SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
            match.range.first,
            match.range.last + 1
        )
        addStringAnnotation(MATH_URL_TAG, match.value, match.range.first, match.range.last + 1)
    }
}
