package com.atomind.chat.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Surface
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atomind.chat.R
import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.ChatMessage
import com.atomind.chat.data.model.REASONING_STEP_MARK
import com.atomind.chat.data.model.Role
import com.atomind.chat.data.model.Usage
import com.atomind.chat.ui.common.AtomindIconButton
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.AtomindDimens
import coil.compose.AsyncImage
import java.io.File
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.graphicsLayer
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalDesignStyle
import kotlinx.coroutines.delay
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.automirrored.outlined.Undo
import android.widget.Toast
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import com.atomind.chat.ui.common.rememberTapFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.text.NumberFormat
import java.util.Locale
import com.atomind.chat.ui.common.LocalAtomSpinAlways
import com.atomind.chat.ui.common.ThinkingAtomIcon
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.atomind.chat.ui.theme.AtomindPalette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState

/** One message in the transcript: user bubble on the right, assistant text full width. */

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageRow(
    message: ChatMessage,
    isLastAssistant: Boolean,
    isThinking: Boolean,
    showUsage: Boolean,
    showReasoning: Boolean,
    reasoningExpanded: Boolean,
    onToggleReasoning: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onSwitchVariant: (Int) -> Unit,
    onToggleExcluded: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onSpeak: () -> Unit,
    onTranslate: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    liveSearch: String? = null,
    hideActions: Boolean = false,
    showTts: Boolean = true,
    ttsSpeaking: Boolean = false,
    ttsLoading: Boolean = false
) {
    val palette = LocalAtomindPalette.current
    val isUser = message.role == Role.USER
    val textColor = if (isUser) palette.userBubbleText else palette.textPrimary
    val sources = citationsOf(message.citations)
    val style = LocalDesignStyle.current
    val isAurora = style == DesignStyle.AURORA
    var showSources by remember(message.id) { mutableStateOf(false) }
    var contextMenuOpen by remember(message.id) { mutableStateOf(false) }
    val userBubbleShape = remember(isAurora) {
        if (isAurora) {
            // Gemini user bubble: generous rounded rectangle with subtle asymmetric top-right corner
            RoundedCornerShape(topStart = 24.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
        } else {
            SquircleShape(
                topStart = AtomindDimens.bubbleRadius,
                topEnd = AtomindDimens.bubbleRadius,
                bottomStart = AtomindDimens.bubbleRadius,
                bottomEnd = AtomindDimens.bubbleRadiusTail,
                smoothing = 0.62f
            )
        }
    }
    val actionsAlpha by animateFloatAsState(
        targetValue = if (isUser || isLastAssistant) 0.92f else 0.56f,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "msgActionsAlpha"
    )
    val bubbleScale by animateFloatAsState(
        targetValue = if (contextMenuOpen) 0.975f else 1f,
        animationSpec = AtomindMotion.spatialFast(),
        label = "msgPressScale"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = bubbleScale; scaleY = bubbleScale }
    ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = if (isUser) Modifier.widthIn(max = 312.dp) else Modifier.fillMaxWidth()
        ) {
            if (isUser) {
                Box {
                    Surface(
                        shape = userBubbleShape,
                        color = if (message.excluded) palette.userBubble.copy(alpha = 0.45f) else palette.userBubble,
                        border = null,
                        modifier = Modifier
                            .clip(userBubbleShape)
                            .combinedClickable(
                                onClick = {},
                                onLongClick = { contextMenuOpen = true }
                            )
                    ) {
                        Column(Modifier.padding(horizontal = 15.dp, vertical = 11.dp)) {
                            AttachmentStrip(message.attachments)
                            if (message.text.isNotBlank()) {
                                SelectionContainer {
                                    Text(
                                        text = message.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = textColor
                                    )
                                }
                            }
                            MessageBadges(message, isUser = true)
                            MessageMeta(message, palette, isUser = true)
                        }
                    }
                    if (contextMenuOpen) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { contextMenuOpen = false },
                            containerColor = palette.sheetBackground,
                            shape = SquircleShape(18.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_edit)) },
                                leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                onClick = { contextMenuOpen = false; onEdit() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_copy)) },
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                                onClick = { contextMenuOpen = false; onCopy() }
                            )
                            if (onTranslate != null && message.text.isNotBlank()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_translate)) },
                                    leadingIcon = { Icon(Icons.Outlined.Translate, null) },
                                    onClick = { contextMenuOpen = false; onTranslate() }
                                )
                            }
                            if (message.edited && message.originalText != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_restore)) },
                                    leadingIcon = { Icon(Icons.Filled.RestartAlt, null) },
                                    onClick = { contextMenuOpen = false; onRestore() }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_retract)) },
                                leadingIcon = {
                                    Icon(
                                        if (message.excluded) Icons.Outlined.Visibility else Icons.Filled.VisibilityOff,
                                        null
                                    )
                                },
                                onClick = { contextMenuOpen = false; onToggleExcluded() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete), color = palette.danger) },
                                leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = palette.danger) },
                                onClick = { contextMenuOpen = false; onDelete() }
                            )
                        }
                    }
                }
            } else {
                // DeepSeek may answer a thinking-mode request without emitting any reasoning
                // text at all (it can skip thinking, and tool-call rounds usually have none), so
                // only show the pendant while there is something to show or nothing else yet.
                val hasThoughts = !message.reasoning.isNullOrBlank()
                if (showReasoning && (hasThoughts || (isThinking && message.text.isBlank()))) {
                    ReasoningBlock(
                        reasoning = message.reasoning.orEmpty(),
                        expanded = reasoningExpanded,
                        streaming = isThinking,
                        onToggle = onToggleReasoning,
                        liveStatus = liveSearch
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (message.text.isNotBlank()) {
                    if (isThinking) {
                        SelectionContainer {
                            MarkdownText(
                                text = message.text,
                                color = if (message.excluded) palette.textSecondary else textColor,
                                streaming = true
                            )
                        }
                    } else {
                        AnimatedContent(
                            targetState = "${message.id}_${message.variantIndex}",
                            transitionSpec = {
                                fadeIn(tween(180, easing = AtomindMotion.EmphasizedDecelerate))
                                    .togetherWith(fadeOut(tween(110, easing = AtomindMotion.EmphasizedAccelerate)))
                            },
                            label = "variantCrossfade"
                        ) { _ ->
                            SelectionContainer {
                                MarkdownText(
                                    text = message.text,
                                    color = if (message.excluded) palette.textSecondary else textColor,
                                    streaming = false
                                )
                            }
                        }
                    }
                }
                // Presented files sit after the reply body: the answer reads first, then the
                // downloadable file cards (like DSH deliverables at the end of a turn).
                PresentedFileCards(message.attachments)
                if (message.error != null) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(AtomindDimens.cardRadius),
                        color = palette.danger.copy(alpha = 0.10f)
                    ) {
                        Text(
                            text = message.error,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.danger
                        )
                    }
                }
                
                if (!sources.isNullOrEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    SearchSourcesButton(count = sources.size) { showSources = true }
                }
                // Keep a progress line only when no reasoning chip is already showing above the
                // text (a model that skips thinking, or hidden reasoning) so a live turn never
                // shows two competing status labels ("思考过程" + "正在输出…").
                val showReasoningChip = showReasoning &&
                    (hasThoughts || (isThinking && message.text.isBlank()))
                AnimatedVisibility(
                    visible = isThinking && !showReasoningChip,
                    enter = fadeIn(tween(200)) + expandVertically(AtomindMotion.spatialFast()),
                    exit = fadeOut(tween(140)) + shrinkVertically(AtomindMotion.spatialFast())
                ) {
                    Row(
                        modifier = Modifier.padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ThinkingAtomIcon(
                            thinking = true,
                            tint = if (style == DesignStyle.AURORA) palette.auroraStart else palette.accent,
                            size = 18.dp,
                            dotColor = if (style == DesignStyle.AURORA) palette.auroraMid else palette.accent,
                            nucleusColor = if (style == DesignStyle.AURORA) palette.auroraEnd else palette.accent,
                            orbitGapColor = palette.background
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = liveSearch?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.chat_streaming),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = if (style == DesignStyle.AURORA) palette.auroraStart else palette.accent
                        )
                    }
                }
                MessageBadges(message, isUser = false)
                MessageMeta(message, palette, isUser = false, showUsage = showUsage)
            }
        }
    }
    // Actions stay hidden while the turn is still running, so the live status atom sits directly
    // under the text instead of being pushed below a row of edit/regenerate buttons.
    AnimatedVisibility(
        visible = !isThinking && !hideActions,
        enter = fadeIn(tween(220, easing = AtomindMotion.EmphasizedDecelerate)) +
            expandVertically(AtomindMotion.spatialFast()),
        exit = fadeOut(tween(120)) + shrinkVertically(AtomindMotion.spatialFast())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .graphicsLayer { alpha = actionsAlpha },
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MessageQuickActions(
                message = message,
                isUser = isUser,
                onCopy = onCopy,
                onEdit = onEdit,
                onRegenerate = onRegenerate,
                onSwitchVariant = onSwitchVariant,
                onToggleExcluded = onToggleExcluded,
                onSpeak = onSpeak,
                onTranslate = onTranslate,
                showTts = showTts,
                ttsSpeaking = ttsSpeaking,
                ttsLoading = ttsLoading
            )
            MessageActionMenu(
                message = message,
                isLastAssistant = isLastAssistant,
                onEdit = onEdit,
                onCopy = onCopy,
                onTranslate = onTranslate,
                onRegenerate = onRegenerate,
                onToggleExcluded = onToggleExcluded,
                onDelete = onDelete,
                onRestore = onRestore
            )
        }
    }
    }
    if (showSources && !sources.isNullOrEmpty()) {
        SearchSourcesSheet(sources = sources, onDismiss = { showSources = false })
    }
}

@Composable
private fun MessageBadges(message: ChatMessage, isUser: Boolean) {
    val palette = LocalAtomindPalette.current
    val labels = buildList {
        if (message.edited) add(stringResource(R.string.chat_edited))
        if (message.excluded) add(stringResource(R.string.chat_excluded))
        if (message.stopped) add(stringResource(R.string.chat_stopped))
    }
    if (labels.isEmpty()) return
    Row(
        modifier = Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        labels.forEach { label ->
            Text(
                text = "· $label",
                style = MaterialTheme.typography.labelSmall,
                color = if (isUser) palette.textTertiary else palette.textTertiary
            )
        }
    }
}

/**
 * The "thinking" affordance: a single atom glyph hugging the left edge while collapsed (no label,
 * no full-width bar). Two dots orbit the atom while the model is thinking; tapping the glyph
 * expands the reasoning text with an animated height change, tapping again folds it back.
 */
@Composable
fun ReasoningBlock(
    reasoning: String,
    expanded: Boolean,
    streaming: Boolean,
    onToggle: () -> Unit,
    liveStatus: String? = null
) {
    val palette = LocalAtomindPalette.current
    val isAurora = LocalDesignStyle.current == DesignStyle.AURORA
    // The chip and the orbit gaps must share the same colour, otherwise the gaps read as dark
    // holes punched into the icon.
    val chipColor = if (palette.isDark) palette.surfaceElevated else palette.surface
    val chipAccent = if (isAurora) palette.accent else palette.accent
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        if (isAurora) {
            // Pure Gemini thinking row: quiet borderless inline text + subtle chevron (no capsule pill)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggle)
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (streaming) {
                    ThinkingAtomIcon(
                        thinking = true,
                        tint = palette.textSecondary,
                        size = 15.dp,
                        dotColor = palette.accent,
                        nucleusColor = palette.accent,
                        orbitGapColor = palette.background
                    )
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    text = when {
                        streaming -> liveStatus?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat_thinking)
                        else -> stringResource(R.string.chat_thinking_label)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = palette.textTertiary
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            // 1:1 Claude thinking row: borderless muted single line + right chevron (zero pill box)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggle)
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThinkingAtomIcon(
                    thinking = streaming || LocalAtomSpinAlways.current,
                    tint = if (streaming) chipAccent else palette.textTertiary,
                    size = 15.dp,
                    dotColor = chipAccent,
                    nucleusColor = chipAccent,
                    orbitGapColor = palette.background
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        streaming -> liveStatus?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat_thinking)
                        else -> stringResource(R.string.chat_thinking_label)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = if (streaming) palette.textSecondary else palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(200)) + expandVertically(tween(280, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing))
        ) {
            Surface(
                shape = RoundedCornerShape(AtomindDimens.cardRadius),
                color = palette.thinkingBackground,
                modifier = Modifier.padding(top = 6.dp)
            ) {
                // Always raw text: switching to markdown once the stream ends made the block
                // visibly jump/grow, and a thought buffer gains nothing from block formatting.
                // Capped height keeps a long chain of thought from swallowing the whole screen.
                val reasoningScroll = rememberScrollState()
                LaunchedEffect(streaming, reasoning.length) {
                    if (streaming) reasoningScroll.scrollTo(reasoningScroll.maxValue)
                }
                Column(
                    modifier = Modifier
                        .heightIn(max = 280.dp)
                        .verticalScroll(reasoningScroll)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    ReasoningBody(reasoning, palette.textSecondary, palette.accent)
                }
            }
        }
    }
}

/**
 * Splits the thinking buffer into its own prose and the search/tool steps interleaved with it.
 * Steps are marked with [REASONING_STEP_MARK]; they get real padding instead of blank lines,
 * which keeps the gap smaller than a line height and survives markdown-less rendering.
 */
@Composable
private fun ReasoningBody(reasoning: String, color: Color, stepColor: Color) {
    val segments = remember(reasoning) {
        val out = mutableListOf<Pair<Boolean, String>>()
        val prose = StringBuilder()
        fun flushProse() {
            if (prose.isNotEmpty()) {
                out += false to prose.toString()
                prose.clear()
            }
        }
        reasoning.split('\n').forEach { line ->
            if (line.startsWith(REASONING_STEP_MARK)) {
                flushProse()
                out += true to line.removePrefix(REASONING_STEP_MARK)
            } else {
                if (prose.isNotEmpty()) prose.append('\n')
                prose.append(line)
            }
        }
        flushProse()
        out
    }
    Column(Modifier.fillMaxWidth()) {
        segments.forEach { (isStep, text) ->
            if (isStep) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = stepColor,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            } else {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = color
                )
            }
        }
    }
}

@Composable
private fun MessageActionMenu(
    message: ChatMessage,
    isLastAssistant: Boolean,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onTranslate: (() -> Unit)? = null,
    onRegenerate: () -> Unit,
    onToggleExcluded: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        AtomindIconButton(
            icon = Icons.Filled.MoreHoriz,
            contentDescription = stringResource(R.string.action_menu),
            onClick = { open = true },
            size = 34.dp,
            iconSize = 17.dp,
            tint = palette.textTertiary.copy(alpha = 0.75f)
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_edit)) },
                leadingIcon = { Icon(Icons.Filled.Edit, null) },
                onClick = { open = false; onEdit() }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_copy)) },
                leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                onClick = { open = false; onCopy() }
            )
            if (onTranslate != null && message.text.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_translate)) },
                    leadingIcon = { Icon(Icons.Outlined.Translate, null) },
                    onClick = { open = false; onTranslate() }
                )
            }
            if (message.edited && message.originalText != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_restore)) },
                    leadingIcon = { Icon(Icons.Filled.RestartAlt, null) },
                    onClick = { open = false; onRestore() }
                )
            }
            if (isLastAssistant) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_regenerate)) },
                    leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                    onClick = { open = false; onRegenerate() }
                )
            }
            if (message.role == Role.USER) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                R.string.action_retract
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            if (message.excluded) Icons.Outlined.Visibility else Icons.Filled.VisibilityOff,
                            null
                        )
                    },
                    onClick = { open = false; onToggleExcluded() }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                leadingIcon = { Icon(Icons.Filled.DeleteOutline, null) },
                onClick = { open = false; onDelete() }
            )
        }
    }
}

/** Attachment previews inside a message: image/video thumbnails and audio/file chips. */
@Composable
fun AttachmentStrip(attachments: List<Attachment>) {
    if (attachments.isEmpty()) return
    val palette = LocalAtomindPalette.current
    val context = LocalContext.current
    var viewer by remember { mutableStateOf<File?>(null) }
    Column(Modifier.padding(bottom = 6.dp)) {
        attachments.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { attachment ->
                    if (attachment.kind == "image" || attachment.mimeType.startsWith("image/")) {
                        val file = remember(attachment.path) { File(attachment.path) }
                        AsyncImage(
                            model = file,
                            contentDescription = attachment.name,
                            // Crop instead of Fit: Fit letterboxes non-square images and the
                            // empty area read as a black frame around the thumbnail.
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewer = file }
                        )
                    } else if (attachment.isVideoAttachment()) {
                        VideoAttachmentThumb(
                            attachment = attachment,
                            sizeDp = 96,
                            cornerDp = 12,
                            onClick = { openAttachmentWithSystem(context, attachment) }
                        )
                    } else if (attachment.isAudioAttachment()) {
                        AudioAttachmentChip(
                            attachment = attachment,
                            onClick = { openAttachmentWithSystem(context, attachment) }
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "📄",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = attachment.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    // Full-screen preview, shared with the pending-attachment strip.
    viewer?.let { file ->
        ZoomableImageDialog(file = file, onDismiss = { viewer = null })
    }
}

private fun formatUsage(usage: Usage): String {
    val total = if (usage.totalTokens > 0) usage.totalTokens
    else usage.promptTokens + usage.completionTokens
    return "${NumberFormat.getIntegerInstance(Locale.getDefault()).format(total)} tokens"
}

/** "12:31 · 1,208 tokens" — time always, token total only when the setting is on. */
@Composable
private fun MessageMeta(
    message: ChatMessage,
    palette: com.atomind.chat.ui.theme.AtomindPalette,
    isUser: Boolean,
    showUsage: Boolean = false
) {
    val time = formatMessageTime(message.createdAt)
    val usage = if (showUsage && message.usage != null) formatUsage(message.usage) else null
    val meta = listOfNotNull(time, usage).joinToString(" · ")
    if (meta.isBlank()) return
    Text(
        text = meta,
        style = MaterialTheme.typography.labelSmall,
        color = palette.textTertiary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

private fun formatMessageTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val moment = Instant.ofEpochMilli(timestamp).atZone(zone)
    val pattern = if (moment.toLocalDate() == LocalDate.now(zone)) "HH:mm" else "MM-dd HH:mm"
    return moment.format(DateTimeFormatter.ofPattern(pattern))
}

/** Inline undo (toggle context exclusion) and copy, matching the message menu. */
@Composable
private fun MessageQuickActions(
    message: ChatMessage,
    isUser: Boolean,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onSwitchVariant: (Int) -> Unit,
    onToggleExcluded: () -> Unit,
    onSpeak: () -> Unit,
    onTranslate: (() -> Unit)? = null,
    showTts: Boolean = true,
    ttsSpeaking: Boolean = false,
    ttsLoading: Boolean = false
) {
    val palette = LocalAtomindPalette.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1300)
            copied = false
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        if (isUser) {
            AtomindIconButton(
                icon = Icons.Filled.Edit,
                contentDescription = stringResource(R.string.action_edit),
                onClick = onEdit,
                size = 34.dp,
                iconSize = 15.dp,
                tint = if (message.edited) palette.accent else palette.textTertiary.copy(alpha = 0.8f)
            )
            AtomindIconButton(
                icon = Icons.AutoMirrored.Outlined.Undo,
                contentDescription = stringResource(
                    R.string.action_retract
                ),
                onClick = onToggleExcluded,
                size = 34.dp,
                iconSize = 16.dp,
                tint = if (message.excluded) palette.accent else palette.textTertiary.copy(alpha = 0.8f)
            )
        } else {
            AtomindIconButton(
                icon = Icons.Filled.Edit,
                contentDescription = stringResource(R.string.action_edit),
                onClick = onEdit,
                size = 34.dp,
                iconSize = 15.dp,
                tint = if (message.edited) palette.accent else palette.textTertiary.copy(alpha = 0.8f)
            )
            if (ttsLoading && showTts) {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 1.6.dp,
                        color = palette.accent
                    )
                }
            } else if (showTts) {
                AtomindIconButton(
                    icon = if (ttsSpeaking) Icons.Filled.Stop else Icons.Filled.VolumeUp,
                    contentDescription = stringResource(
                        if (ttsSpeaking) R.string.action_stop else R.string.action_speak
                    ),
                    onClick = onSpeak,
                    size = 34.dp,
                    iconSize = if (ttsSpeaking) 14.dp else 16.dp,
                    tint = if (ttsSpeaking) palette.accent else palette.textTertiary.copy(alpha = 0.8f)
                )
            }
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable {
                    copied = true
                    onCopy()
                },
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = copied,
                transitionSpec = { AtomindMotion.iconMorphTransform() },
                label = "copyIconMorph"
            ) { isCopied ->
                Icon(
                    imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.action_copy),
                    tint = if (isCopied) palette.success else palette.textTertiary.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (onTranslate != null && message.text.isNotBlank()) {
            AtomindIconButton(
                icon = Icons.Outlined.Translate,
                contentDescription = stringResource(R.string.action_translate),
                onClick = onTranslate,
                size = 34.dp,
                iconSize = 16.dp,
                tint = palette.textTertiary.copy(alpha = 0.85f)
            )
        }
        if (!isUser) {
            // A/B takes: only shown once the reply has been regenerated at least once.
            if (message.variants.size > 1) {
                val index = message.variantIndex.coerceIn(0, message.variants.lastIndex)
                // Takes are stored newest-first; display them oldest→newest so the newest one reads
                // n/n, and make the arrows walk that same direction.
                Text(
                    text = "${message.variants.size - index}/${message.variants.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                AtomindIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = null,
                    onClick = { onSwitchVariant(index + 1) },
                    size = 32.dp,
                    iconSize = 16.dp,
                    tint = palette.textTertiary,
                    enabled = index < message.variants.lastIndex
                )
                AtomindIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    onClick = { onSwitchVariant(index - 1) },
                    size = 32.dp,
                    iconSize = 16.dp,
                    tint = palette.textTertiary,
                    enabled = index > 0
                )
            }
            AtomindIconButton(
                icon = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.chat_regenerate),
                onClick = onRegenerate,
                size = 34.dp,
                iconSize = 15.dp,
                tint = palette.textTertiary.copy(alpha = 0.8f)
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Markdown-lite renderer: fenced code, headings, lists, quotes, bold/italic/inline-code.
// Deliberately small: no external parser, no HTML, no network images.
// ---------------------------------------------------------------------------------------------

@Composable
fun MarkdownText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    streaming: Boolean = false
) {
    // One renderer for everything: markdown structure stays intact and inline maths is drawn as
    // bitmaps inside the text, so code fences/lists and formulas no longer fight each other.
    MarkdownBody(text = text, color = color, modifier = modifier, streaming = streaming)
}

@Composable
private fun MarkdownBlocks(text: String, color: Color) {
    val palette = LocalAtomindPalette.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val tap = rememberTapFeedback()
    val linkColor = palette.accent
    val blocks = remember(text) { parseBlocks(text) }
    val base = LocalTextStyle.current
    Column(Modifier.fillMaxWidth()) {
        blocks.forEach { block ->
                when (block) {
                    is MdBlock.Code -> {
                        // DSH-style: a ```latex/```tex fence is shown as a formula, not source.
                        val mathSource = remember(block.text, block.language) { latexBlockSource(block.language, block.text) }
                        val mathBitmap = mathSource?.let { source ->
                            val px = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.fontSize.toPx() }
                            remember(source, color) { latexBitmap(source, px, color.toArgb()) }
                        }
                        if (mathBitmap != null) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = mathBitmap.asImageBitmap(),
                                    contentDescription = mathSource
                                )
                            }
                        } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = palette.codeBackground
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = block.language.ifBlank { "code" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textTertiary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AtomindIconButton(
                                        icon = Icons.Filled.ContentCopy,
                                        contentDescription = stringResource(R.string.action_copy),
                                        onClick = {
                                            tap()
                                            clipboard.setText(AnnotatedString(block.text))
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.copied),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        size = 28.dp,
                                        iconSize = 15.dp,
                                        tint = palette.textTertiary
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = block.text,
                                    style = base.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp
                                    ),
                                    color = palette.codeText
                                )
                            }
                        }
                        }
                    }
                    is MdBlock.Heading -> {
                        Text(
                            text = block.text,
                            style = MaterialTheme.typography.titleMedium,
                            color = color,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    is MdBlock.Bullet -> {
                        Row(Modifier.padding(vertical = 1.dp)) {
                            Text("•  ", style = MaterialTheme.typography.bodyLarge, color = color)
                            MathInlineMarkdown(block.text, color, linkColor)
                        }
                    }
                    is MdBlock.Numbered -> {
                        Row(Modifier.padding(vertical = 1.dp)) {
                            Text(
                                "${block.number}.  ",
                                style = MaterialTheme.typography.bodyLarge,
                                color = color
                            )
                            InlineMarkdown(block.text, color, linkColor)
                        }
                    }
                    is MdBlock.Quote -> {
                        Row(
                            Modifier
                                .padding(vertical = 4.dp)
                                .fillMaxWidth()
                        ) {
                            Box(
                                Modifier
                                    .padding(end = 10.dp)
                                    .size(width = 3.dp, height = 18.dp)
                                    .background(palette.borderStrong)
                            )
                            MathInlineMarkdown(block.text, palette.textSecondary, linkColor)
                        }
                    }
                    is MdBlock.Paragraph -> MathInlineMarkdown(block.text, color, linkColor)
                    MdBlock.Spacer -> Spacer(Modifier.height(10.dp))
                }
            }
        }
}

private const val URL_TAG = "URL"
private val urlRegex = Regex("(https?://[^\\s<>()\\[\\]]+|www\\.[^\\s<>()\\[\\]]+)")

@Composable
private fun InlineMarkdown(text: String, color: Color, linkColor: Color) {
    val rendered = remember(text, color, linkColor) {
        val codes = mutableListOf<Pair<String, String>>()
        inline(text, color, linkColor, codes) to codes
    }
    InlineText(rendered.first, rendered.second, color, linkColor)
}

/** Draws inline text that may carry rounded code chips and latex bitmaps. */
@Composable
private fun InlineText(
    annotated: AnnotatedString,
    codes: List<Pair<String, String>>,
    color: Color,
    linkColor: Color
) {
    val uriHandler = LocalUriHandler.current
    val inlineContent = codeContents(codes, color)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp, color = color),
        inlineContent = inlineContent,
        onTextLayout = { layout = it },
        modifier = Modifier.pointerInput(annotated) {
            detectTapGestures { position ->
                val result = layout ?: return@detectTapGestures
                val offset = result.getOffsetForPosition(position)
                annotated.getStringAnnotations(URL_TAG, offset, offset)
                    .firstOrNull()
                    ?.let { runCatching { uriHandler.openUri(it.item) } }
            }
        }
    )
}

/** Rounded background chips, matching how DSH renders inline code. */
@Composable
private fun codeContents(
    codes: List<Pair<String, String>>,
    color: Color
): Map<String, InlineTextContent> = codes.associate { (id, code) ->
    // 13sp inside a 16sp body: per glyph 0.49em latin / 0.81em CJK, plus chip padding.
    val em = code.sumOf { ch -> if (ch.code < 0x2E80) 0.49 else 0.81 } + 0.55
    id to InlineTextContent(
        Placeholder(
            width = em.em,
            height = 1.1.em,
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextBottom
        )
    ) {
        Box(
            Modifier
                .background(color.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = code,
                fontSize = 13.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                color = color,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MathInlineMarkdown(text: String, color: Color, linkColor: Color) {
    val parts = remember(text) { splitMath(text) }
    if (parts.none { it is MathPart.Formula }) {
        InlineMarkdown(text, color, linkColor)
        return
    }
    val displayOnly = (parts.singleOrNull() as? MathPart.Formula)?.takeIf { it.display }
    if (displayOnly != null) {
        MathDisplayFormula(displayOnly.latex, color)
        return
    }
    val density = LocalDensity.current
    val basePx = with(density) { MaterialTheme.typography.bodyLarge.fontSize.toPx() }
    val argb = color.toArgb()
    val rendered = remember(text, color, basePx) {
        val codes = mutableListOf<Pair<String, String>>()
        val mathContent = linkedMapOf<String, InlineTextContent>()
        val annotated = buildAnnotatedString {
            var index = 0
            parts.forEach { part ->
                when (part) {
                    is MathPart.Text -> append(inline(part.text, color, linkColor, codes))
                    is MathPart.Formula -> {
                        val bitmap = latexBitmap(part.latex, basePx, argb)
                        if (bitmap == null) {
                            append(part.latex)
                        } else {
                            val id = "math${index}"
                            appendInlineContent(id, part.latex)
                            mathContent[id] = InlineTextContent(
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
                index++
            }
        }
        Triple(annotated, codes, mathContent)
    }
    val uriHandler = LocalUriHandler.current
    val annotated = rendered.first
    val inlineContent = codeContents(rendered.second, color) + rendered.third
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp, color = color),
        inlineContent = inlineContent,
        onTextLayout = { layout = it },
        modifier = Modifier.pointerInput(annotated) {
            detectTapGestures { position ->
                val result = layout ?: return@detectTapGestures
                val offset = result.getOffsetForPosition(position)
                annotated.getStringAnnotations(URL_TAG, offset, offset)
                    .firstOrNull()
                    ?.let { runCatching { uriHandler.openUri(it.item) } }
            }
        }
    )
}

private fun inline(
    text: String,
    baseColor: Color,
    linkColor: Color,
    codes: MutableList<Pair<String, String>> = mutableListOf()
): AnnotatedString = buildAnnotatedString {
    fun chip(code: String) {
        val id = "code${codes.size}"
        codes += id to code
        appendInlineContent(id, code)
    }
    var i = 0
    while (i < text.length) {
        val rest = text.substring(i)
        when {
            rest.startsWith("**") -> {
                val end = text.indexOf("**", i + 2)
                if (end < 0) { append(rest); i = text.length }
                else {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                }
            }
            rest.startsWith("```") -> {
                val end = text.indexOf("```", i + 3)
                if (end < 0) { append("```"); i += 3 }
                else {
                    val code = text.substring(i + 3, end)
                    if (code.isBlank()) append("``````") else chip(code)
                    i = end + 3
                }
            }
            rest.startsWith("`") -> {
                val end = text.indexOf('`', i + 1)
                when {
                    end < 0 -> { append(rest); i = text.length }
                    end == i + 1 -> { append("`"); i++ }
                    else -> { chip(text.substring(i + 1, end)); i = end + 1 }
                }
            }
            rest.startsWith("*") && rest.length > 1 -> {
                val end = text.indexOf('*', i + 1)
                if (end < 0) { append(rest); i = text.length }
                else {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
    urlRegex.findAll(text).forEach { match ->
        addStyle(
            SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
            match.range.first,
            match.range.last + 1
        )
        addStringAnnotation(URL_TAG, match.value, match.range.first, match.range.last + 1)
    }
}

internal sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class Numbered(val number: Int, val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val language: String, val text: String) : MdBlock
    data object Spacer : MdBlock
}


/** Returns the LaTeX source for a fenced math block, or null when it is ordinary code. */
internal fun latexBlockSource(language: String, code: String): String? {
    val lang = language.trim().lowercase()
    if (lang != "latex" && lang != "tex" && lang != "math") return null
    var body = code.trim()
    if (body.startsWith("$$") && body.endsWith("$$") && body.length > 4) {
        body = body.substring(2, body.length - 2)
    }
    if (body.startsWith("\\[") && body.endsWith("\\]")) {
        body = body.substring(2, body.length - 2)
    }
    return body.trim().ifBlank { null }
}

internal fun parseBlocks(source: String): List<MdBlock> {
    val out = ArrayList<MdBlock>()
    val lines = source.replace("\r\n", "\n").trimEnd().split('\n')
    var i = 0
    val paragraph = StringBuilder()

    fun flush() {
        if (paragraph.isNotEmpty()) {
            out += MdBlock.Paragraph(paragraph.toString().trim())
            paragraph.clear()
        }
    }

    val fencePattern = Regex("^\\s*(`{3,})(.*)$")
    while (i < lines.size) {
        val raw = lines[i]
        val line = raw.trimEnd()
        val fence = fencePattern.find(line)
        when {
            fence != null -> {
                flush()
                val ticks = fence.groupValues[1]
                val lang = fence.groupValues[2].trim()
                // A closing fence is a line of backticks only: an inner ``` block inside a
                // ```` block must not terminate the outer one.
                val closeFence = Regex("^`{" + ticks.length + ",}$")
                val start = i
                val code = StringBuilder()
                i++
                while (i < lines.size && !closeFence.matches(lines[i].trim())) {
                    code.append(lines[i]).append('\n')
                    i++
                }
                if (i >= lines.size) {
                    // Unterminated fence (models sometimes emit one stray ```` while explaining):
                    // treat it as ordinary text instead of swallowing the rest of the message.
                    out += MdBlock.Paragraph(line.trim())
                    i = start + 1
                } else {
                    out += MdBlock.Code(lang, code.toString().trimEnd('\n'))
                }
            }
            line.isBlank() -> {
                flush()
                if (out.isNotEmpty() && out.last() != MdBlock.Spacer) out += MdBlock.Spacer
            }
            line.startsWith("### ") -> { flush(); out += MdBlock.Heading(line.removePrefix("### ").trim()) }
            line.startsWith("## ") -> { flush(); out += MdBlock.Heading(line.removePrefix("## ").trim()) }
            line.startsWith("# ") -> { flush(); out += MdBlock.Heading(line.removePrefix("# ").trim()) }
            line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> {
                flush(); out += MdBlock.Bullet(line.trimStart().substring(2).trim())
            }
            Regex("^\\s*\\d+[.)]\\s+").containsMatchIn(line) -> {
                flush()
                val m = Regex("^\\s*(\\d+)[.)]\\s+(.*)$").find(line)!!
                out += MdBlock.Numbered(m.groupValues[1].toIntOrNull() ?: 1, m.groupValues[2].trim())
            }
            line.trimStart().startsWith("> ") -> {
                flush(); out += MdBlock.Quote(line.trimStart().substring(2).trim())
            }
            else -> {
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(line.trim())
            }
        }
        i++
    }
    flush()
    return out
}

/** One web source cited by a DeepSeek answer. */
internal data class Citation(val title: String, val url: String)

private fun citationsOf(raw: String?): List<Citation>? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        val arr = Json.parseToJsonElement(raw) as? JsonArray ?: return@runCatching emptyList()
        val seen = mutableSetOf<String>()
        arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val inner = obj["url_citation"] as? JsonObject ?: obj
            val url = inner.stringOrNull("url") ?: return@mapNotNull null
            if (!seen.add(url)) return@mapNotNull null
            Citation(title = inner.stringOrNull("title")?.takeIf { it.isNotBlank() } ?: url, url = url)
        }.take(6)
    }.getOrNull()
}

private fun JsonObject.stringOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

/** Collapsible log of DeepSeek's server-side search/fetch steps for this answer. */
@Composable
private fun SearchTraceBlock(trace: String) {
    val palette = LocalAtomindPalette.current
    var expanded by remember(trace) { mutableStateOf(false) }
    val tap = rememberTapFeedback()
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (palette.isDark) palette.surfaceElevated else palette.surface)
                .clickable {
                    tap()
                    expanded = !expanded
                }
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Public,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.chat_search_trace),
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(160)) + expandVertically(tween(220)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180))
        ) {
            Surface(
                shape = RoundedCornerShape(AtomindDimens.cardRadius),
                color = palette.thinkingBackground,
                modifier = Modifier.padding(top = 6.dp)
            ) {
                Text(
                    text = trace.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchSourcesButton(count: Int, onClick: () -> Unit) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(AtomindDimens.chipRadius))
            .clickable { tap(); onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Outlined.Public,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.chat_sources),
            style = MaterialTheme.typography.labelMedium,
            color = palette.accent
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchSourcesSheet(sources: List<Citation>, onDismiss: () -> Unit) {
    val palette = LocalAtomindPalette.current
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surfaceElevated,
        contentColor = palette.textPrimary,
        dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle(color = palette.borderStrong) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AtomindDimens.gutter)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = stringResource(R.string.chat_sources),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(12.dp))
            sources.forEach { source ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { runCatching { uriHandler.openUri(source.url) } }
                        .padding(horizontal = 4.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = source.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = source.url,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
