package com.atomind.chat.ui.chat

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.SquircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.atomind.chat.R
import com.atomind.chat.ui.common.AtomindIconButton
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.common.rememberTapFeedback
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString.Builder
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.geometry.Offset
import android.widget.Toast

private const val MD_URL = "MD_URL"
private const val MD_INLINE_CODE = "MD_INLINE_CODE"

/**
 * Streaming friendly markdown entry point.
 *
 * Ported from DeepSeek chat-demo's `useThrottleMarkdownRender`: while streaming, the next commit
 * waits for roughly twice the measured cost of the previous parse (clamped to 2 s). A long,
 * expensive reply therefore stops re-parsing on every token, while a short reply still feels
 * instant. A finished (non-streaming) message always renders the final text immediately.
 */
private const val MAX_STREAM_WAIT_MS = 2_000L
// Soft Claude-style fade-in tail applied to the newest characters while streaming.
private const val STREAM_FADE_TAIL_CHARS = 18

@Composable
internal fun MarkdownBody(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    streaming: Boolean = false
) {
    val latest by rememberUpdatedState(text)
    var shown by remember { mutableStateOf(if (streaming) "" else text) }
    var revealPos by remember { mutableFloatStateOf(if (streaming) 0f else text.length.toFloat()) }
    // Parse cost measured on the composition thread; the streaming loop only reads it.
    val parseCostNs = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    LaunchedEffect(streaming) {
        if (!streaming) {
            shown = latest
            revealPos = latest.length.toFloat()
            return@LaunchedEffect
        }
        // On remount mid-stream, seed close to current tail so existing text doesn't re-type.
        if (shown.isEmpty() && latest.isNotEmpty()) {
            val seed = (latest.length - 28).coerceAtLeast(0)
            revealPos = seed.toFloat()
            shown = latest.substring(0, seed)
        }
        var lastFrameNs = 0L
        var lastParseMs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                val dtSec = if (lastFrameNs == 0L) 0.016f else ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.004f, 0.064f)
                lastFrameNs = nowNs
                val target = latest
                val targetLen = target.length
                if (targetLen < revealPos) {
                    revealPos = targetLen.toFloat()
                } else {
                    val backlog = targetLen - revealPos
                    if (backlog > 0f) {
                        // Smooth adaptive reveal: calm glide on slow upstream bursts (~30 chars/s),
                        // quick catch-up on large chunks so output never lags awkwardly behind.
                        val speed = (30f + backlog * 5.2f).coerceIn(30f, 960f)
                        revealPos = (revealPos + speed * dtSec).coerceAtMost(targetLen.toFloat())
                    }
                }
                val shownLen = revealPos.toInt().coerceIn(0, targetLen)
                val safeLen = if (shownLen in 1 until targetLen && Character.isHighSurrogate(target[shownLen - 1])) shownLen - 1 else shownLen
                val costMs = parseCostNs.get() / 1_000_000L
                val nowMs = nowNs / 1_000_000L
                val minIntervalMs = if (targetLen < 900) 0L else (costMs * 2).coerceIn(16L, MAX_STREAM_WAIT_MS)
                if (nowMs - lastParseMs >= minIntervalMs || safeLen == targetLen) {
                    val nextShown = if (safeLen >= targetLen) target else target.substring(0, safeLen)
                    if (shown != nextShown) {
                        shown = nextShown
                        lastParseMs = nowMs
                    }
                }
            }
        }
    }
    LaunchedEffect(text, streaming) {
        if (!streaming && shown != text) {
            shown = text
            revealPos = text.length.toFloat()
        }
    }
    val blocks = remember(shown) {
        val start = System.nanoTime()
        val parsed = Md2.parse(shown, useCache = !streaming)
        parseCostNs.set(System.nanoTime() - start)
        parsed
    }
    val tailRemaining = if (streaming) (latest.length - shown.length) else 0
    Column(modifier.fillMaxWidth()) {
        blocks.forEachIndexed { idx, block ->
            MarkdownBlock(
                block = block,
                color = color,
                streaming = streaming,
                fadeTail = streaming && idx == blocks.lastIndex && tailRemaining > 0
            )
        }
    }
}

@Composable
private fun MarkdownBlock(
    block: MdBlock2,
    color: Color,
    streaming: Boolean,
    fadeTail: Boolean = false
) {
    val palette = LocalAtomindPalette.current
    val base = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp, color = color)
    when (block) {
        is MdBlock2.Paragraph -> InlineBody(block.lines.joinToString("\n"), color, base, fadeTail = fadeTail)
        is MdBlock2.Heading -> {
            val style = when (block.level) {
                1 -> MaterialTheme.typography.headlineSmall
                2 -> MaterialTheme.typography.titleLarge
                else -> MaterialTheme.typography.titleMedium
            }
            InlineBody(
                block.text,
                color,
                style.copy(color = color),
                Modifier.padding(top = if (block.level == 1) 14.dp else 10.dp, bottom = 3.dp),
                fadeTail = fadeTail
            )
        }
        is MdBlock2.Bullet -> Row(Modifier.padding(vertical = 1.dp)) {
            Text("•  ", style = base)
            InlineBody(block.text, color, base, Modifier.weight(1f), fadeTail = fadeTail)
        }
        is MdBlock2.Numbered -> Row(Modifier.padding(vertical = 1.dp)) {
            Text("${block.number}.  ", style = base)
            InlineBody(block.text, color, base, Modifier.weight(1f), fadeTail = fadeTail)
        }
        is MdBlock2.Quote -> Row(
            Modifier
                .padding(vertical = 6.dp)
                .fillMaxWidth()
                .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
        ) {
            Box(
                Modifier
                    .padding(end = 12.dp, top = 2.dp, bottom = 2.dp)
                    .width(2.5.dp)
                    .fillMaxHeight()
                    .background(palette.accent.copy(alpha = 0.55f), SquircleShape.Capsule)
            )
            InlineBody(block.text, palette.textSecondary, base.copy(color = palette.textSecondary))
        }
        is MdBlock2.Rule -> Box(
            Modifier
                .padding(vertical = 10.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.border)
        )
        MdBlock2.Spacer -> Spacer(Modifier.height(10.dp))
        is MdBlock2.Math -> MathDisplayFormula(block.latex, color)
        is MdBlock2.Table -> MarkdownTable(block, color)
        is MdBlock2.Code -> {
            val lang = block.language.trim()
            val mathSource = remember(block.text, lang) { latexBlockSource(lang, block.text) }
            when {
                mathSource != null -> MathDisplayFormula(mathSource, color)
                lang.equals("mermaid", ignoreCase = true) ->
                    MermaidBlock(block.text, palette.isDark, streaming)
                else -> CodeCard(lang, block.text)
            }
        }
    }
}

@Composable
private fun MarkdownTable(table: MdBlock2.Table, color: Color) {
    val palette = LocalAtomindPalette.current
    val style = MaterialTheme.typography.bodyMedium.copy(color = color)
    val dense = MaterialTheme.typography.bodyMedium.copy(color = color, fontWeight = FontWeight.SemiBold)
    val colCount = maxOf(table.header.size, table.rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val needsScroll = colCount > 3
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = SquircleShape(14.dp),
        color = palette.surface.copy(alpha = if (palette.isDark) 0.55f else 0.7f),
        border = BorderStroke(0.75.dp, palette.border)
    ) {
        Column(
            modifier = if (needsScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(vertical = 8.dp, horizontal = 4.dp)) {
                table.header.forEach { cell ->
                    val cellMod = if (needsScroll) Modifier.width(128.dp) else Modifier.weight(1f)
                    Box(cellMod.padding(horizontal = 10.dp)) {
                        InlineBody(cell, color, dense)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(palette.dividerSubtle))
            table.rows.forEachIndexed { idx, row ->
                Row(Modifier.padding(vertical = 8.dp, horizontal = 4.dp)) {
                    row.forEach { cell ->
                        val cellMod = if (needsScroll) Modifier.width(128.dp) else Modifier.weight(1f)
                        Box(cellMod.padding(horizontal = 10.dp)) {
                            InlineBody(cell, color, style)
                        }
                    }
                }
                if (idx != table.rows.lastIndex) {
                    Box(Modifier.fillMaxWidth().height(0.75.dp).background(palette.dividerSubtle))
                }
            }
        }
    }
}

@Composable
internal fun CodeCard(language: String, code: String) {
    val palette = LocalAtomindPalette.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val tap = rememberTapFeedback()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1400)
            copied = false
        }
    }
    val highlighted = remember(code, language, palette.style, palette.isDark) {
        highlightCode(code, language, palette)
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = SquircleShape(16.dp),
        color = palette.codeBackground,
        border = BorderStroke(0.75.dp, palette.border)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface.copy(alpha = if (palette.isDark) 0.48f else 0.6f))
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(SquircleShape(10.dp))
                        .clickable {
                            tap()
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                            Toast.makeText(context, context.getString(R.string.chat_code_copied), Toast.LENGTH_SHORT).show()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = copied,
                        transitionSpec = { AtomindMotion.iconMorphTransform() },
                        label = "codeCopyMorph"
                    ) { isCopied ->
                        Icon(
                            imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.action_copy),
                            tint = if (isCopied) palette.success else palette.textTertiary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(palette.dividerSubtle))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = highlighted,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    ),
                    color = palette.codeText
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Inline rendering
// ---------------------------------------------------------------------------------------------

@Composable
private fun InlineBody(
    text: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    fadeTail: Boolean = false
) {
    if (text.isEmpty()) return
    val density = LocalDensity.current
    val basePx = with(density) { style.fontSize.toPx() }.coerceAtLeast(1f)
    val argb = color.toArgb()
    val palette = LocalAtomindPalette.current
    val rendered = remember(text, color, style, basePx, fadeTail, palette.inlineCodeBackground, palette.inlineCodeText, palette.accent) {
        val maths = linkedMapOf<String, Pair<String, Bitmap?>>()
        var mathIndex = 0
        val annotated = buildAnnotatedString {
            val inlineBg = palette.inlineCodeBackground; val inlineFg = palette.inlineCodeText; val linkFg = palette.accent; appendTokens(Md2.inline(text), maths, basePx, argb, color, inlineBg, inlineFg, linkFg) { index ->
                "m${index}_${mathIndex++}"
            }
            if (fadeTail && length > 0) {
                val tailStart = (length - STREAM_FADE_TAIL_CHARS).coerceAtLeast(0)
                val tailLen = length - tailStart
                for (i in 0 until tailLen) {
                    val progress = (tailLen - i).toFloat() / tailLen.toFloat()
                    val alpha = (1f - progress * 0.72f).coerceIn(0.28f, 1f)
                    addStyle(
                        SpanStyle(color = color.copy(alpha = alpha)),
                        start = tailStart + i,
                        end = tailStart + i + 1
                    )
                }
            }
        }
        annotated to maths
    }
    val inlineContent = remember(rendered, basePx) {
        buildMap<String, InlineTextContent> {
            rendered.second.forEach { (id, pair) ->
                val bitmap = pair.second ?: return@forEach
                put(
                    id,
                    InlineTextContent(
                        Placeholder(
                            width = (bitmap.width / basePx).em,
                            height = (bitmap.height / basePx).em,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.TextBottom
                        )
                    ) {
                        Image(bitmap.asImageBitmap(), contentDescription = pair.first)
                    }
                )
            }
        }
    }
    val uriHandler = LocalUriHandler.current
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val inlineBg = palette.inlineCodeBackground
    val inlineCodeRanges = remember(rendered.first) {
        rendered.first.getStringAnnotations(MD_INLINE_CODE, 0, rendered.first.length)
            .map { it.start to it.end }
    }
    Text(
        text = rendered.first,
        style = style,
        inlineContent = inlineContent,
        onTextLayout = { layout = it },
        modifier = modifier
            .drawBehind {
                val tlr = layout ?: return@drawBehind
                if (inlineCodeRanges.isEmpty()) return@drawBehind
                val hPad = 4.dp.toPx()
                val vPad = 1.dp.toPx()
                val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                for ((start, end) in inlineCodeRanges) {
                    if (start >= end || end > tlr.layoutInput.text.length) continue
                    val firstLine = tlr.getLineForOffset(start)
                    val lastLine = tlr.getLineForOffset((end - 1).coerceAtLeast(start))
                    for (line in firstLine..lastLine) {
                        val segStart = if (line == firstLine) start else tlr.getLineStart(line)
                        val segEnd = if (line == lastLine) end else tlr.getLineEnd(line, visibleEnd = true)
                        if (segEnd <= segStart) continue
                        val boxStart = tlr.getBoundingBox(segStart)
                        val boxEnd = tlr.getBoundingBox((segEnd - 1).coerceAtLeast(segStart))
                        val left = minOf(boxStart.left, boxEnd.left) - hPad
                        val right = maxOf(boxStart.right, boxEnd.right) + hPad
                        val top = tlr.getLineTop(line) + vPad
                        val bottom = tlr.getLineBottom(line) - vPad
                        if (right > left && bottom > top) {
                            drawRoundRect(
                                color = inlineBg,
                                topLeft = Offset(left, top),
                                size = Size(right - left, bottom - top),
                                cornerRadius = radius
                            )
                        }
                    }
                }
            }
            .pointerInput(rendered.first) {
                detectTapGesturesCompat(rendered.first, layout) { url ->
                    runCatching { uriHandler.openUri(url) }
                }
            }
    )
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendTokens(
    tokens: List<Inline2>,
    maths: LinkedHashMap<String, Pair<String, Bitmap?>>,
    basePx: Float,
    argb: Int,
    color: Color,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    idFor: (Int) -> String
) {
    tokens.forEach { token ->
        when (token) {
            is Inline2.Text -> append(token.text)
            Inline2.Break -> append('\n')
            is Inline2.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                appendTokens(token.children, maths, basePx, argb, color, inlineCodeBg, inlineCodeFg, linkColor, idFor)
            }
            is Inline2.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                appendTokens(token.children, maths, basePx, argb, color, inlineCodeBg, inlineCodeFg, linkColor, idFor)
            }
            is Inline2.CodeSpan -> {
                // Mark range with MD_INLINE_CODE and paint rounded DSH-style capsules via drawBehind
                // so inline code wraps naturally across lines AND gets smooth rounded corners.
                val codeStart = length
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 0.88.em,
                        color = inlineCodeFg
                    )
                ) { append(" ${token.code} ") }
                addStringAnnotation(MD_INLINE_CODE, "1", codeStart, length)
            }
            is Inline2.Link -> {
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                    append(token.label)
                }
                if (!token.url.isNullOrBlank()) {
                    addStringAnnotation(MD_URL, token.url, length - token.label.length, length)
                }
            }
            is Inline2.Formula -> {
                val bitmap = latexBitmap(token.latex, basePx, argb)
                if (bitmap == null) {
                    append(token.latex)
                } else {
                    val id = idFor(maths.size)
                    maths[id] = token.latex to bitmap
                    appendInlineContent(id, token.latex)
                }
            }
        }
    }
}

private suspend fun PointerInputScope.detectTapGesturesCompat(
    annotated: AnnotatedString,
    layout: TextLayoutResult?,
    onUrl: (String) -> Unit
) {
    detectTapGestures { position: Offset ->
        val result = layout ?: return@detectTapGestures
        val offset = result.getOffsetForPosition(position)
        annotated.getStringAnnotations(MD_URL, offset, offset).firstOrNull()?.let { it -> onUrl(it.item) }
    }
}
