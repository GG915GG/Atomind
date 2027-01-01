package com.atomind.chat.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.atomind.chat.R
import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.Efforts
import com.atomind.chat.data.model.ModelInfo
import com.atomind.chat.ui.common.AtomindIconButton
import com.atomind.chat.ui.common.SendArrowIcon
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.design.AtomindCirclePressIndication
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.LiquidGlassSurface
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.design.defaultComposerGlassStyle
import com.atomind.chat.ui.design.defaultPillGlassStyle
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.LocalDesignStyle
import com.atomind.chat.vm.AppUiState
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@Immutable
internal data class ComposerUiState(
    val pending: List<Attachment>,
    val generating: Boolean,
    val canSend: Boolean,
    val currentModel: ModelInfo?,
    val effortId: String?,
    val webSearch: Boolean,
    val hasProviders: Boolean,
    val hasConversation: Boolean,
    val sendOnEnter: Boolean,
    val incognito: Boolean
)

/**
 * Liquid-glass morphing Composer faithful to the user's Claude & Gemini recordings:
 * - Resting / empty-unfocused: sleek single-row liquid-glass capsule (+ | hint | mic | send/wave).
 * - Focused / drafting / attachments / active chat: smoothly expands into a sculpted squircle
 *   card with a bottom control row revealing the model + effort pill & web-search pill.
 * - Recording: dot-matrix waveform bar with stop button (inspired by Gemini recording).
 * - Full Send <-> Stop <-> Mic morphing, real sendOnEnter wiring, smooth attachment animations.
 */
@Composable
internal fun LiquidComposer(
    ui: ComposerUiState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttach: () -> Unit,
    onRemovePending: (Attachment) -> Unit,
    onRequestModel: () -> Unit,
    modelMenuOpen: Boolean,
    attachMenuOpen: Boolean = false,
    onToggleSearch: () -> Unit,
    recording: Boolean,
    transcribing: Boolean,
    onToggleVoice: () -> Unit,
    onCancelVoice: () -> Unit = {},
    levelProvider: () -> Float,
    onTop: (Int) -> Unit,
    onHeight: (Int) -> Unit,
    onAttachBounds: (left: Float, top: Float, right: Float, bottom: Float) -> Unit = { _, _, _, _ -> },
    voiceTranscript: String?,
    onVoiceConsumed: () -> Unit,
    onComposerFocus: (Boolean) -> Unit,
    imeVisible: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val style = LocalDesignStyle.current
    val tap = rememberTapFeedback()
    val focus = LocalFocusManager.current
    val fieldFocus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var prevImeVisible by remember { mutableStateOf(imeVisible) }
    // When the user dismisses the soft keyboard (back key / hide key / swipe), Android keeps
    // EditText focus unless we explicitly clear it — without this, the composer stays stuck expanded.
    LaunchedEffect(imeVisible, modelMenuOpen, recording, transcribing) {
        if (prevImeVisible && !imeVisible && focused && !modelMenuOpen && !recording && !transcribing) {
            focus.clearFocus(force = true)
        }
        prevImeVisible = imeVisible
    }
    var pendingPreview by remember { mutableStateOf<File?>(null) }
    var fieldValue by remember { mutableStateOf(TextFieldValue(draft, TextRange(draft.length))) }
    val attachRotation by animateFloatAsState(
        targetValue = if (attachMenuOpen) 495f else 0f,
        animationSpec = tween(durationMillis = 320, easing = AtomindMotion.EmphasizedDecelerate),
        label = "attachPlusRotation"
    )

    LaunchedEffect(draft) {
        if (draft != fieldValue.text) {
            fieldValue = TextFieldValue(draft, TextRange(draft.length))
        }
    }
    LaunchedEffect(voiceTranscript) {
        val transcript = voiceTranscript ?: return@LaunchedEffect
        val cur = fieldValue.text
        val sel = fieldValue.selection
        val start = sel.start.coerceIn(0, cur.length)
        val end = sel.end.coerceIn(start, cur.length)
        val sep = if (start > 0 && cur[start - 1] != ' ' && cur[start - 1] != '\n') " " else ""
        val next = cur.substring(0, start) + sep + transcript + cur.substring(end)
        val cursor = start + sep.length + transcript.length
        fieldValue = TextFieldValue(next, TextRange(cursor))
        onDraftChange(next)
        onVoiceConsumed()
    }

    val hasDraft = draft.isNotBlank() || ui.pending.isNotEmpty()
    // Smooth morph: single-line capsule when idle/unfocused, tall rounded panel when drafting/focused/model menu open.
    val isAurora = style == DesignStyle.AURORA
    // Sticky multiline state for AURORA (Gemini App 1:1 behavior):
    // 1) idle (not focused, IME closed): narrow stadium pill (80.3% width)
    // 2) focused / IME up (single-line): wider stadium pill (90.1% width)
    // 3) focused + typing (single-line): still wider stadium pill (90.1% width)
    // 4) multiline (lineCount > 1 or newline) OR attachments present: latches to rounded-rect card
    // 5) deleting back down to 1 line stays latched as a rounded-rect card until cleared & idle
    var auroraLineCount by remember { mutableStateOf(1) }
    var auroraCardLatched by remember { mutableStateOf(false) }
    LaunchedEffect(isAurora, auroraLineCount, ui.pending.size, draft, focused, imeVisible) {
        if (!isAurora) {
            auroraCardLatched = false
            auroraLineCount = 1
        } else if (auroraLineCount > 1 || draft.contains('\n') || ui.pending.isNotEmpty()) {
            auroraCardLatched = true
        } else if (draft.isEmpty() && ui.pending.isEmpty() && !focused && !imeVisible) {
            auroraCardLatched = false
        }
    }
    val auroraCard = isAurora && auroraCardLatched
    // In AURORA the model switcher sits in the top-left header, so opening it must not expand the composer.
    val expanded = !isAurora && (focused || imeVisible || hasDraft || modelMenuOpen || recording || transcribing)
    val glassBase = defaultComposerGlassStyle()
    // Composer rim: one restrained neutral grey-white hairline (3px @ 3.5x = 0.85dp).
    // No terracotta / aurora accent glow on focus — focus only lifts the hairline slightly.
    val composerRim = remember(focused, palette.isDark, palette.border) {
        if (palette.isDark) {
            Color.White.copy(alpha = if (focused) 0.24f else 0.16f)
        } else {
            palette.border.copy(alpha = if (focused) (palette.border.alpha * 1.4f).coerceAtMost(1f) else palette.border.alpha)
        }
    }
    val focusedGlass = remember(glassBase, focused, composerRim, isAurora) {
        if (isAurora) {
            glassBase
        } else {
            glassBase.copy(
                borderColor = composerRim,
                highlightTopColor = Color.Transparent,
                highlightBottomColor = Color.Transparent
            )
        }
    }
    val cornerDp by animateDpAsState(
        targetValue = if (expanded) 24.dp else 40.dp,
        animationSpec = AtomindMotion.spatialDefault(),
        label = "composerCorner"
    )
    val verticalPadDp by animateDpAsState(
        targetValue = when {
            auroraCard -> 14.dp
            expanded -> if (isAurora) 13.dp else 10.dp
            isAurora -> 13.dp
            else -> 8.dp
        },
        animationSpec = AtomindMotion.spatialDefault(),
        label = "composerPadV"
    )
    val composerSidePadDp by animateDpAsState(
        targetValue = when {
            // Measured 1:1 from 1440px @ 3.5x Gemini App video & screenshots:
            // idle (not focused, IME closed, pill): 142px / 3.5 = 40.5dp (80.3% screen width)
            // active (focused OR IME up OR latched card): 71px / 3.5 = 20.3dp (90.1% screen width)
            isAurora && !focused && !imeVisible && !auroraCard -> 40.5.dp
            isAurora -> 20.3.dp
            else -> AtomindDimens.gutter
        },
        animationSpec = AtomindMotion.spatialDefault(),
        label = "composerSidePad"
    )
    val fieldHorizontalPadDp by animateDpAsState(
        targetValue = if (expanded) 8.dp else 4.dp,
        animationSpec = AtomindMotion.spatialDefault(),
        label = "fieldPadH"
    )
    val fieldTopPadDp by animateDpAsState(
        targetValue = if (expanded) 2.dp else 0.dp,
        animationSpec = AtomindMotion.spatialDefault(),
        label = "fieldPadTop"
    )
    val textScale by animateFloatAsState(
        targetValue = if (expanded) 1.0f else 0.99f,
        animationSpec = AtomindMotion.spatialFast(),
        label = "fieldScale"
    )
    val composerShape = remember(cornerDp, expanded) {
        SquircleShape(cornerDp, smoothing = if (expanded) 0.58f else 0.42f)
    }

    val modelLabel = remember(ui.currentModel, ui.effortId) {
        val name = ui.currentModel?.displayName?.ifBlank { ui.currentModel.id } ?: ""
        val eff = ui.effortId?.takeIf { it.isNotBlank() && it != Efforts.NONE }
        when {
            name.isBlank() -> ""
            eff != null -> "${name.take(18)} · ${eff.replaceFirstChar { it.uppercase(Locale.ROOT) }}"
            else -> name.take(22)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords -> onTop(coords.positionInWindow().y.toInt()) }
            .onSizeChanged { onHeight(it.height) }
            .navigationBarsPadding()
            .padding(horizontal = composerSidePadDp)
            .padding(top = 6.dp, bottom = if (isAurora) 20.dp else 22.dp)
    ) {
        // Attachment strip ABOVE composer (WARM only; AURORA renders attachments INSIDE the card)
        AnimatedVisibility(
            visible = !isAurora && ui.pending.isNotEmpty(),
            enter = fadeIn(tween(200)) + expandVertically(AtomindMotion.spatialFast()),
            exit = fadeOut(tween(150)) + shrinkVertically(AtomindMotion.spatialFast())
        ) {
            Column(Modifier.padding(bottom = 8.dp)) {
                ui.pending.chunked(4).forEach { rowItems ->
                    Row(
                        modifier = Modifier.padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { attachment ->
                            PendingAttachmentThumb(
                                attachment = attachment,
                                onRemove = { onRemovePending(attachment) },
                                onOpen = { pendingPreview = it }
                            )
                        }
                    }
                }
            }
        }
        pendingPreview?.let { file ->
            ZoomableImageDialog(file = file, onDismiss = { pendingPreview = null })
        }

        // Sculpted Liquid Glass Composer
        // Single unified inner content slot so BasicTextField keeps its exact composition
        // identity, focus and IME session across collapsed <-> expanded AND theme switches.
        val composerBody: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isAurora) Modifier.heightIn(min = 76.dp) else Modifier)
                    .padding(
                        start = when {
                            auroraCard -> 14.dp
                            isAurora -> 16.dp
                            else -> 10.dp
                        },
                        top = verticalPadDp,
                        end = when {
                            auroraCard -> 14.dp
                            isAurora -> 13.dp
                            else -> 10.dp
                        },
                        bottom = verticalPadDp
                    ),
                verticalArrangement = if (isAurora && !auroraCard) Arrangement.Center else Arrangement.Top
            ) {
                val voiceActive = recording || transcribing
                var voiceLevel by remember { mutableFloatStateOf(0f) }
                var voiceTick by remember { mutableIntStateOf(0) }
                LaunchedEffect(recording) {
                    if (!recording) { voiceLevel = 0f; return@LaunchedEffect }
                    while (recording) {
                        voiceLevel = levelProvider()
                        voiceTick++
                        delay(40)
                    }
                }
                // AURORA: attachments live INSIDE the rounded-rect composer card (top row)
                AnimatedVisibility(
                    visible = isAurora && ui.pending.isNotEmpty() && !voiceActive,
                    enter = fadeIn(tween(180)) + expandVertically(AtomindMotion.spatialFast()),
                    exit = fadeOut(tween(130)) + shrinkVertically(AtomindMotion.spatialFast())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 2.dp, end = 2.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ui.pending.forEach { attachment ->
                            PendingAttachmentThumb(
                                attachment = attachment,
                                onRemove = { onRemovePending(attachment) },
                                onOpen = { pendingPreview = it }
                            )
                        }
                    }
                }

                // AURORA (Gemini-style) recording / transcribing bar: centered symmetric breathing bars,
                // never forces the IME closed.
                AnimatedVisibility(
                    visible = isAurora && voiceActive,
                    enter = fadeIn(tween(200, easing = AtomindMotion.EmphasizedDecelerate)) +
                        scaleIn(AtomindMotion.spatialFast(), initialScale = 0.94f) +
                        expandVertically(AtomindMotion.spatialFast()),
                    exit = fadeOut(tween(130, easing = AtomindMotion.EmphasizedAccelerate)) +
                        scaleOut(tween(130), targetScale = 0.94f) +
                        shrinkVertically(AtomindMotion.spatialFast())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedContent(
                            targetState = transcribing,
                            transitionSpec = {
                                (fadeIn(tween(180, easing = AtomindMotion.EmphasizedDecelerate)) +
                                    scaleIn(tween(180, easing = AtomindMotion.EmphasizedDecelerate), initialScale = 0.96f))
                                    .togetherWith(
                                        fadeOut(tween(120, easing = AtomindMotion.EmphasizedAccelerate)) +
                                            scaleOut(tween(120), targetScale = 0.96f)
                                    )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = "auroraVoicePhase"
                        ) { isTrans ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        if (isTrans) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onCancelVoice),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_cancel),
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.voice_transcribing),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary
                                )
                            }
                            Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.4.dp,
                                    color = if (palette.isDark) Color(0xFF4F74FF) else palette.accent,
                                    trackColor = if (palette.isDark) Color(0xFF263995).copy(alpha = 0.45f) else palette.accentSoft
                                )
                            }
                        } else {
                            SymmetricWaveformMeter(
                                level = voiceLevel,
                                color = if (palette.isDark) Color(0xFFE8EAED) else palette.textPrimary,
                                modifier = Modifier.weight(1f).padding(start = 6.dp, end = 12.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = AtomindCirclePressIndication
                                    ) { tap(); onToggleVoice() },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(Modifier.size(20.dp)) {
                                    val s = 1.8.dp.toPx()
                                    drawRoundRect(
                                        color = if (palette.isDark) Color(0xFFE8EAED) else palette.textPrimary,
                                        topLeft = Offset(s / 2f, s / 2f),
                                        size = Size(size.width - s, size.height - s),
                                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = s)
                                    )
                                }
                            }
                        }
                        }
                        }
                    }
                }

                // Primary row — ONE unified layout tree. The ComposerTextField below stays mounted at the
                // exact same composition call-site across the collapsed <-> expanded morph, so its node
                // identity, focus and the IME input session are NEVER destroyed when `expanded` flips
                // (the old if/else duplicated BasicTextField, so tapping killed the IME session instantly).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedVisibility(
                        visible = (isAurora && !auroraCard && !voiceActive) || (!isAurora && !expanded),
                        enter = fadeIn(tween(190, easing = AtomindMotion.EmphasizedDecelerate)) +
                            expandHorizontally(AtomindMotion.spatialFast()),
                        exit = fadeOut(tween(120)) +
                            shrinkHorizontally(AtomindMotion.spatialFast())
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isAurora) {
                                val attachDesc = stringResource(R.string.attach_title)
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = AtomindCirclePressIndication
                                        ) { tap(); onAttach() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ThinPlusIcon(
                                        tint = palette.textPrimary.copy(alpha = 0.88f),
                                        size = 23.dp,
                                        contentDescription = attachDesc
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                            } else {
                                AtomindIconButton(
                                    icon = Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.attach_title),
                                    onClick = onAttach,
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            val pos = coords.positionInWindow()
                                            onAttachBounds(pos.x, pos.y, pos.x + coords.size.width, pos.y + coords.size.height)
                                        }
                                        .graphicsLayer { rotationZ = attachRotation },
                                    size = 40.dp,
                                    iconSize = 22.dp,
                                    tint = palette.textPrimary,
                                    background = if (palette.isDark) Color(0xFF313131) else palette.surfaceElevated
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                        }
                    }
                    val hideAuroraField = isAurora && voiceActive
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (hideAuroraField) Modifier.height(0.dp)
                                else Modifier
                                    .heightIn(min = if (auroraCard) 32.dp else if (isAurora) 48.dp else 40.dp)
                                    .padding(horizontal = if (auroraCard) 6.dp else fieldHorizontalPadDp)
                                    .padding(top = fieldTopPadDp)
                            )
                            .graphicsLayer {
                                alpha = if (hideAuroraField) 0f else 1f
                                scaleX = textScale
                                scaleY = textScale
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            // Tapping the capsule's empty area focuses the field and raises the IME.
                            // pointerInput (not clickable) avoids adding a focusable node that could
                            // steal focus from the BasicTextField.
                            .pointerInput(Unit) {
                                detectTapGestures { fieldFocus.requestFocus() }
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        ComposerTextField(
                            value = fieldValue,
                            onValueChange = { next ->
                                fieldValue = next
                                onDraftChange(next.text)
                            },
                            hint = stringResource(
                                when {
                                    ui.incognito -> R.string.chat_composer_hint_incognito
                                    ui.currentModel != null && isAurora -> R.string.chat_input_hint_aurora_model
                                    ui.currentModel != null -> R.string.chat_input_hint_warm_model
                                    else -> R.string.chat_input_hint
                                },
                                ui.currentModel?.let { composerModelBrand(it) }.orEmpty()
                            ),
                            sendOnEnter = ui.sendOnEnter,
                            onSend = {
                                if (hasDraft && ui.canSend) onSend()
                            },
                            onFocusChanged = {
                                if (focused != it) {
                                    focused = it
                                    onComposerFocus(it)
                                }
                            },
                            isAurora = isAurora,
                            onLineCount = { count -> if (isAurora) auroraLineCount = count },
                            modifier = Modifier.focusRequester(fieldFocus)
                        )
                    }
                    AnimatedVisibility(
                        visible = (isAurora && !auroraCard && !voiceActive) || (!isAurora && !expanded),
                        enter = fadeIn(tween(190, easing = AtomindMotion.EmphasizedDecelerate)) +
                            expandHorizontally(AtomindMotion.spatialFast()),
                        exit = fadeOut(tween(120)) +
                            shrinkHorizontally(AtomindMotion.spatialFast())
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(if (isAurora) 8.dp else 6.dp))
                            VoiceButton(
                                recording = recording,
                                transcribing = transcribing,
                                onClick = onToggleVoice,
                                idleBackground = if (isAurora) Color.Transparent
                                else if (palette.isDark) Color(0xFF313131) else palette.surfaceElevated,
                                sizeDp = if (isAurora) 38 else 40,
                                iconSizeDp = if (isAurora) 22 else 20
                            )
                            // Reference 1440p spacing between mic glyph and primary round button (~20dp visual gap)
                            Spacer(Modifier.width(if (isAurora) 10.dp else 8.dp))
                            SendStopButton(
                                generating = ui.generating,
                                ready = hasDraft && ui.canSend,
                                canSend = ui.canSend,
                                onSend = onSend,
                                onStop = onStop,
                                onRequestModel = onRequestModel,
                                onClearFocus = { focus.clearFocus() },
                                sizeDp = if (isAurora) 46 else 40
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = (expanded && !isAurora) || (auroraCard && !voiceActive),
                    enter = fadeIn(tween(210, delayMillis = 35, easing = AtomindMotion.EmphasizedDecelerate)) +
                        expandVertically(AtomindMotion.spatialDefault()),
                    exit = fadeOut(tween(130)) +
                        shrinkVertically(AtomindMotion.spatialFast())
                ) {
                    Column {
                    Spacer(Modifier.height(8.dp))
                    // Expanded control row (matching the keyboard-up state in the recording)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val warmVoiceMode = when {
                            isAurora -> 0
                            transcribing -> 2
                            recording -> 1
                            else -> 0
                        }
                        AnimatedContent(
                            targetState = warmVoiceMode,
                            transitionSpec = {
                                (fadeIn(tween(190, easing = AtomindMotion.EmphasizedDecelerate)) +
                                    scaleIn(AtomindMotion.spatialFast(), initialScale = 0.95f))
                                    .togetherWith(
                                        fadeOut(tween(125, easing = AtomindMotion.EmphasizedAccelerate)) +
                                            scaleOut(tween(125), targetScale = 0.95f)
                                    )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = "warmControlRow"
                        ) { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        if (mode != 0) {
                            // WARM (Claude-style) recording / transcribing bar: X | dense right->left waveform | stop | send
                            AtomindIconButton(
                                icon = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                                onClick = onCancelVoice,
                                size = 38.dp,
                                iconSize = 19.dp,
                                tint = palette.textPrimary,
                                background = if (palette.isDark) Color(0xFF323232) else palette.surface
                            )
                            Spacer(Modifier.width(10.dp))
                            if (mode == 2) {
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(R.string.voice_transcribing),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(19.dp),
                                        strokeWidth = 2.dp,
                                        color = palette.textPrimary
                                    )
                                }
                            } else {
                                DotWaveformMeter(
                                    level = voiceLevel,
                                    tick = voiceTick,
                                    color = palette.textPrimary,
                                    secondaryColor = palette.textTertiary.copy(alpha = 0.55f),
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (palette.isDark) Color(0xFF323232) else palette.surface)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = AtomindCirclePressIndication
                                        ) { tap(); onToggleVoice() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(palette.textPrimary)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            SendStopButton(
                                generating = false,
                                ready = false,
                                canSend = ui.canSend,
                                onSend = {},
                                onStop = {},
                                onRequestModel = onRequestModel,
                                onClearFocus = { focus.clearFocus() },
                                sizeDp = 40
                            )
                        } else {
                        if (isAurora) {
                            val attachDesc = stringResource(R.string.attach_title)
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = AtomindCirclePressIndication
                                    ) { tap(); onAttach() },
                                contentAlignment = Alignment.Center
                            ) {
                                ThinPlusIcon(
                                    tint = palette.textPrimary.copy(alpha = 0.88f),
                                    size = 23.dp,
                                    contentDescription = attachDesc
                                )
                            }
                        } else {
                            AtomindIconButton(
                                icon = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.attach_title),
                                onClick = onAttach,
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        val pos = coords.positionInWindow()
                                        onAttachBounds(pos.x, pos.y, pos.x + coords.size.width, pos.y + coords.size.height)
                                    }
                                    .graphicsLayer { rotationZ = attachRotation },
                                size = 38.dp,
                                iconSize = 21.dp,
                                tint = palette.textSecondary,
                                background = palette.surface.copy(alpha = if (palette.isDark) 0.55f else 0.72f)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        // In AURORA the model switcher lives at the top-left header (exact Gemini layout),
                        // keeping the composer clean with just attach & web search.
                        if (!isAurora) {
                            ModelPill(
                                label = modelLabel.ifEmpty { stringResource(R.string.chat_models_label) },
                                active = modelMenuOpen,
                                missing = ui.currentModel == null,
                                onClick = onRequestModel
                            )
                            Spacer(Modifier.width(6.dp))
                            // Web search toggle pill (WARM only; AURORA keeps globe in the top bar)
                            val searchBg by animateColorAsState(
                                targetValue = if (ui.webSearch) palette.accentSoft else Color.Transparent,
                                animationSpec = tween(AtomindMotion.QuickMs),
                                label = "webSearchBg"
                            )
                            val searchTint by animateColorAsState(
                                targetValue = if (ui.webSearch) palette.accent else palette.textSecondary,
                                animationSpec = tween(AtomindMotion.QuickMs),
                                label = "webSearchTint"
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(searchBg)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = AtomindCirclePressIndication
                                    ) { tap(); onToggleSearch() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = stringResource(
                                        if (ui.webSearch) R.string.chat_search_on else R.string.chat_search_off
                                    ),
                                    tint = searchTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        VoiceButton(
                            recording = recording,
                            transcribing = transcribing,
                            onClick = onToggleVoice,
                            idleBackground = if (isAurora) Color.Transparent
                            else if (palette.isDark) Color(0xFF313131) else palette.surfaceElevated,
                            sizeDp = if (isAurora) 38 else 40,
                            iconSizeDp = if (isAurora) 22 else 20
                        )
                        Spacer(Modifier.width(if (isAurora) 10.dp else 8.dp))
                        SendStopButton(
                            generating = ui.generating,
                            ready = hasDraft && ui.canSend,
                            canSend = ui.canSend,
                            onSend = onSend,
                            onStop = onStop,
                            onRequestModel = onRequestModel,
                            onClearFocus = { focus.clearFocus() },
                            sizeDp = if (isAurora) 46 else 40
                        )
                        }
                        }
                        }
                    }
                    }
                }
            }
        }
        if (isAurora) {
            // Pure Gemini flat borderless composer:
            // - Single-line or voice recording/transcribing: exact stadium pill (rectangle + 2 semicircles, r = h/2)
            // - Latched card (multiline or attachments present): softer larger-radius rounded-rect (32dp), stays latched even
            //   if extra lines are deleted back down to 1 line.
            val voiceActive = recording || transcribing
            val auroraShape = remember(auroraCard, voiceActive) {
                if (auroraCard && !voiceActive) RoundedCornerShape(32.dp) else RoundedCornerShape(percent = 50)
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = AtomindMotion.spatialDefault()),
                shape = auroraShape,
                color = palette.surface,
                tonalElevation = 0.dp,
                shadowElevation = if (palette.isDark) 0.dp else 2.dp,
                border = null
            ) {
                composerBody()
            }
        } else {
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = AtomindMotion.spatialDefault()),
                shape = composerShape,
                cornerRadius = cornerDp,
                isCapsule = !expanded,
                style = focusedGlass
            ) {
                composerBody()
            }
        }

        // Animated missing-model warning (no hard pop)
        AnimatedVisibility(
            visible = ui.currentModel == null && ui.hasConversation,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(120)) + shrinkVertically()
        ) {
            Text(
                text = stringResource(
                    if (!ui.hasProviders) R.string.error_no_provider else R.string.error_no_model
                ),
                style = MaterialTheme.typography.labelSmall,
                color = palette.warning,
                modifier = Modifier
                    .padding(top = 6.dp, start = 14.dp)
                    .clickable(onClick = onRequestModel)
            )
        }
    }
}

@Composable
private fun ComposerTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    hint: String,
    sendOnEnter: Boolean,
    onSend: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    isAurora: Boolean = false,
    onLineCount: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    // includeFontPadding=false removes Android's asymmetric top ascent padding so the Chinese
    // placeholder sits optically centred on the same axis as the + / mic / send circles.
    // WARM (Claude): +1 size (17sp). AURORA (Gemini): +3 sizes (19sp, matching 63px glyph height @ 3.5x).
    val fontSize = if (isAurora) 19.sp else 17.sp
    val lineHeight = if (isAurora) 26.sp else 23.sp
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = fontSize,
        lineHeight = lineHeight,
        color = palette.textPrimary,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 28.dp, max = 160.dp)
            .onFocusChanged { onFocusChanged(it.isFocused) },
        textStyle = textStyle,
        cursorBrush = SolidColor(palette.accent),
        keyboardOptions = KeyboardOptions(
            imeAction = if (sendOnEnter) ImeAction.Send else ImeAction.Default
        ),
        keyboardActions = KeyboardActions(
            onSend = { if (sendOnEnter) onSend() }
        ),
        onTextLayout = { layout -> onLineCount(layout.lineCount) },
        decorationBox = { inner ->
            // Vertically centre both the placeholder and the editable text inside the field box.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.text.isEmpty()) {
                    Text(
                        text = hint,
                        style = textStyle.copy(color = palette.textTertiary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                inner()
            }
        }
    )
}

@Composable
private fun ModelPill(
    label: String,
    active: Boolean,
    missing: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    val bg by animateColorAsState(
        targetValue = when {
            active -> palette.accentSoft
            missing -> palette.warning.copy(alpha = 0.14f)
            else -> palette.surface.copy(alpha = if (palette.isDark) 0.50f else 0.72f)
        },
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "modelPillBg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            active -> palette.accent
            missing -> palette.warning
            else -> palette.textSecondary
        },
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "modelPillFg"
    )
    Row(
        modifier = Modifier
            .clip(SquircleShape.Capsule)
            .background(bg)
            .clickable { tap(); onClick() }
            .padding(start = 11.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 152.dp)
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun VoiceButton(
    recording: Boolean,
    transcribing: Boolean,
    onClick: () -> Unit,
    idleBackground: Color = Color.Transparent,
    sizeDp: Int = 38,
    iconSizeDp: Int = 20
) {
    val palette = LocalAtomindPalette.current
    val style = LocalDesignStyle.current
    val isAurora = style == DesignStyle.AURORA
    val tap = rememberTapFeedback()
    val mode = when {
        transcribing -> 2
        recording -> 1
        else -> 0
    }
    AnimatedContent(
        targetState = mode,
        transitionSpec = { AtomindMotion.iconMorphTransform() },
        label = "voiceBtn"
    ) { state ->
        when (state) {
            2 -> Box(Modifier.size(sizeDp.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    strokeWidth = 1.9.dp,
                    color = palette.accent
                )
            }
            1 -> AtomindIconButton(
                icon = Icons.Filled.Stop,
                contentDescription = stringResource(R.string.chat_voice_tap_stop),
                onClick = onClick,
                size = sizeDp.dp,
                iconSize = 18.dp,
                tint = palette.danger,
                background = palette.danger.copy(alpha = 0.14f)
            )
            else -> if (isAurora) {
                val micDesc = stringResource(R.string.voice_input)
                val micTint = if (palette.isDark) Color(0xFFEAEAEA) else palette.textSecondary
                Box(
                    modifier = Modifier
                        .size(sizeDp.dp)
                        .clip(CircleShape)
                        .background(idleBackground)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = AtomindCirclePressIndication
                        ) {
                            tap()
                            onClick()
                        }
                        .semantics { contentDescription = micDesc },
                    contentAlignment = Alignment.Center
                ) {
                    ThinHollowMicIcon(tint = micTint, size = (iconSizeDp + 4).dp)
                }
            } else AtomindIconButton(
                icon = Icons.Outlined.Mic,
                contentDescription = stringResource(R.string.voice_input),
                onClick = onClick,
                size = sizeDp.dp,
                iconSize = iconSizeDp.dp,
                tint = if (idleBackground != Color.Transparent) palette.textPrimary else palette.textSecondary,
                background = idleBackground
            )
        }
    }
}

/** Ultra-thin hollow-capsule microphone glyph matching the Gemini composer reference. */
@Composable
private fun ThinHollowMicIcon(
    tint: Color,
    size: androidx.compose.ui.unit.Dp = 25.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.068f).coerceAtLeast(1.35.dp.toPx())
        val strokeStyle = androidx.compose.ui.graphics.drawscope.Stroke(
            width = stroke,
            cap = StrokeCap.Round,
            join = androidx.compose.ui.graphics.StrokeJoin.Round
        )
        val cx = w * 0.5f
        // Hollow rounded capsule head
        val headW = w * 0.28f
        val headH = h * 0.44f
        val headTop = h * 0.14f
        drawRoundRect(
            color = tint,
            topLeft = Offset(cx - headW / 2f, headTop),
            size = androidx.compose.ui.geometry.Size(headW, headH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(headW / 2f, headW / 2f),
            style = strokeStyle
        )
        // U-shaped cradle arc
        val cradleW = w * 0.54f
        val cradleH = h * 0.40f
        val cradleTop = h * 0.30f
        drawArc(
            color = tint,
            startAngle = 14f,
            sweepAngle = 152f,
            useCenter = false,
            topLeft = Offset(cx - cradleW / 2f, cradleTop),
            size = androidx.compose.ui.geometry.Size(cradleW, cradleH),
            style = strokeStyle
        )
        // Short bottom stem (no wide base foot, faithful to Gemini reference)
        val arcBottom = cradleTop + cradleH
        drawLine(
            color = tint,
            start = Offset(cx, arcBottom),
            end = Offset(cx, h * 0.85f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/** Large, crisp, ultra-thin pure cross (+) glyph matching Gemini composer left attach icon. */
@Composable
private fun ThinPlusIcon(
    tint: Color,
    size: androidx.compose.ui.unit.Dp = 23.dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    val semanticsMod = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else Modifier
    Canvas(modifier = modifier.size(size).then(semanticsMod)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val stroke = (w * 0.068f).coerceAtLeast(1.4.dp.toPx())
        val arm = w * 0.42f
        drawLine(tint, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
private fun SendStopButton(
    generating: Boolean,
    ready: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onRequestModel: () -> Unit,
    onClearFocus: () -> Unit,
    sizeDp: Int = 38
) {
    val palette = LocalAtomindPalette.current
    val style = LocalDesignStyle.current
    val tap = rememberTapFeedback()
    val isAurora = style == DesignStyle.AURORA
    val bg by animateColorAsState(
        targetValue = when {
            generating -> palette.accent
            ready && isAurora -> if (palette.isDark) Color(0xFF263995) else palette.accent
            ready -> palette.accent
            isAurora -> palette.accentSoft
            else -> if (palette.isDark) Color(0xFFEBEBEB) else Color(0xFF141413)
        },
        animationSpec = tween(AtomindMotion.MorphMs, easing = AtomindMotion.EmphasizedDecelerate),
        label = "sendBg"
    )
    val tint by animateColorAsState(
        targetValue = when {
            generating -> palette.onAccent
            ready && isAurora -> if (palette.isDark) Color(0xFFDFE3FF) else palette.onAccent
            ready -> palette.onAccent
            isAurora -> if (palette.isDark) palette.textPrimary.copy(alpha = 0.92f) else palette.accent
            else -> if (palette.isDark) Color(0xFF181818) else Color(0xFFFAF9F5)
        },
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "sendTint"
    )
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = AtomindCirclePressIndication
            ) {
                tap()
                when {
                    generating -> onStop()
                    ready -> onSend()
                    !canSend -> onRequestModel()
                    else -> onClearFocus()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = generating,
            transitionSpec = { AtomindMotion.iconMorphTransform() },
            label = "sendStopGlyph"
        ) { isGen ->
            if (isGen) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = stringResource(R.string.action_stop),
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                SendArrowIcon(
                    tint = tint,
                    size = if (isAurora) 22.dp else 18.dp,
                    strokeFraction = if (isAurora) 0.082f else 0.14f,
                    headFraction = if (isAurora) 0.29f else 0.24f,
                    topFraction = if (isAurora) 0.14f else 0.19f,
                    bottomFraction = if (isAurora) 0.86f else 0.82f
                )
            }
        }
    }
}

/** Claude-style dense right-to-left scrolling voice waveform meter. */
@Composable
internal fun DotWaveformMeter(
    level: Float,
    color: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    tick: Int = 0
) {
    val barCount = 36
    val bars = remember { mutableStateListOf<Float>().apply { repeat(barCount) { add(0.06f) } } }
    LaunchedEffect(tick, level) {
        bars.removeAt(0)
        val shaped = Math.pow(level.coerceIn(0f, 1f).toDouble(), 0.72).toFloat()
        bars.add((0.06f + shaped * 0.94f).coerceIn(0.06f, 1f))
    }
    Canvas(modifier = modifier.height(26.dp)) {
        val count = bars.size
        val step = size.width / count
        val dotW = (step * 0.44f).coerceIn(1.8.dp.toPx(), 2.8.dp.toPx())
        val centerY = size.height * 0.5f
        bars.forEachIndexed { idx, v ->
            val h = (size.height * v).coerceAtLeast(dotW)
            val t = idx.toFloat() / (count - 1).coerceAtLeast(1)
            val barColor = androidx.compose.ui.graphics.lerp(secondaryColor, color, (0.35f + 0.65f * t).coerceIn(0f, 1f))
            drawRoundRect(
                color = barColor,
                topLeft = Offset(idx * step + (step - dotW) * 0.5f, centerY - h * 0.5f),
                size = Size(dotW, h),
                cornerRadius = CornerRadius(dotW * 0.5f, dotW * 0.5f)
            )
        }
    }
}

/** Gemini-style symmetric center-out breathing bar visualizer (does NOT scroll right-to-left). */
@Composable
internal fun SymmetricWaveformMeter(
    level: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val smoothLevel by animateFloatAsState(
        targetValue = level.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 65),
        label = "auroraWaveLevel"
    )
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            phase += 0.22f
            delay(40)
        }
    }
    Canvas(modifier = modifier.height(28.dp)) {
        val count = 35
        val center = (count - 1) * 0.5f
        val step = size.width / count
        val barW = (step * 0.42f).coerceIn(1.6.dp.toPx(), 2.6.dp.toPx())
        val centerY = size.height * 0.5f
        for (i in 0 until count) {
            val dist = kotlin.math.abs(i - center) / center.coerceAtLeast(1f)
            // Bell envelope so center bars reach tall while outer edges settle to fine dots.
            val envelope = kotlin.math.exp((-dist * dist * 3.8f).toDouble()).toFloat()
            val ripple = 0.62f + 0.38f * kotlin.math.sin((phase + i * 0.62f).toDouble()).toFloat()
            val energy = (0.06f + smoothLevel * 0.94f * envelope * ripple).coerceIn(0.06f, 1f)
            val h = (size.height * energy).coerceAtLeast(barW)
            val alpha = (0.30f + 0.70f * envelope * (0.45f + 0.55f * smoothLevel)).coerceIn(0.28f, 1f)
            drawRoundRect(
                color = color.copy(alpha = alpha),
                topLeft = Offset(i * step + (step - barW) * 0.5f, centerY - h * 0.5f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f)
            )
        }
    }
}

/**
 * Sculpted Liquid Glass model & effort picker menu with smooth slide navigation between levels.
 */
@Composable
internal fun LiquidModelMenu(
    state: AppUiState,
    level: Int,
    query: String,
    onQuery: (String) -> Unit,
    onLevel: (Int) -> Unit,
    onPickModel: (String, String) -> Unit,
    onPickEffort: (String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val settings = state.settings
    val currentModel = state.currentModel
    val effort = state.conversation?.effortId
    val effortText = if (effort.isNullOrBlank() || effort == Efforts.NONE) "Off"
    else effort.replaceFirstChar { it.uppercase(Locale.ROOT) }
    val menuShape = remember { SquircleShape(22.dp, smoothing = 0.62f) }

    LiquidGlassSurface(
        modifier = modifier
            .widthIn(min = 252.dp, max = 328.dp)
            .animateContentSize(AtomindMotion.spatialFast()),
        shape = menuShape,
        cornerRadius = 22.dp,
        style = defaultPillGlassStyle(strong = true)
    ) {
        Column(Modifier.padding(vertical = 8.dp)) {
            AnimatedContent(
                targetState = level,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally(tween(220, easing = AtomindMotion.EmphasizedDecelerate)) { it / 4 } + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally(tween(160)) { -it / 5 } + fadeOut(tween(120)))
                    } else {
                        (slideInHorizontally(tween(220, easing = AtomindMotion.EmphasizedDecelerate)) { -it / 4 } + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally(tween(160)) { it / 5 } + fadeOut(tween(120)))
                    }
                },
                label = "modelMenuLevel"
            ) { lvl ->
                Column {
                    if (lvl > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLevel(0) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (lvl == 1) R.string.chat_models_label else R.string.chat_model_effort_label
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textPrimary
                            )
                        }
                        HorizontalDivider(thickness = AtomindDimens.hairline, color = palette.dividerSubtle)
                    }
                    when (lvl) {
                        0 -> {
                            MenuEntryRow(
                                title = stringResource(R.string.chat_models_label),
                                value = currentModel?.displayName?.ifBlank { currentModel.id } ?: "—",
                                onClick = { onLevel(1) }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                thickness = AtomindDimens.hairline,
                                color = palette.dividerSubtle
                            )
                            MenuEntryRow(
                                title = stringResource(R.string.chat_model_effort_label),
                                value = effortText,
                                onClick = { onLevel(2) }
                            )
                        }
                        1 -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = query,
                                    onValueChange = onQuery,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                                    cursorBrush = SolidColor(palette.accent),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        if (query.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.chat_model_search),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.textTertiary
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }
                            HorizontalDivider(thickness = AtomindDimens.hairline, color = palette.dividerSubtle)
                            val shownProviders = settings.providers.filter {
                                !settings.chatProvidersConfigured || settings.chatProviders.contains(it.id)
                            }
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                for (provider in shownProviders) {
                                    val enabled = settings.enabledModels[provider.id]
                                    val models = state.modelsByProvider[provider.id].orEmpty()
                                        .filter { enabled == null || enabled.contains(it.id) }
                                        .filter {
                                            query.isBlank() ||
                                                it.displayName.contains(query, ignoreCase = true) ||
                                                it.id.contains(query, ignoreCase = true)
                                        }
                                    if (models.isEmpty()) continue
                                    Text(
                                        text = provider.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textTertiary,
                                        modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp)
                                    )
                                    for (model in models) {
                                        val selected = currentModel?.providerId == model.providerId && currentModel.id == model.id
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = model.displayName.ifBlank { model.id },
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                                    ),
                                                    color = if (selected) palette.accent else palette.textPrimary
                                                )
                                            },
                                            trailingIcon = {
                                                if (selected) {
                                                    Icon(Icons.Filled.Check, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                                }
                                            },
                                            onClick = { onPickModel(model.providerId, model.id) }
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            val levels = (currentModel?.efforts.orEmpty())
                                .ifEmpty { listOf(Efforts.NONE, Efforts.LOW, Efforts.HIGH, Efforts.MAX) }
                            val cleaned = levels.filter { it.isNotBlank() }
                                .let { if (it.contains(Efforts.NONE) || it.isEmpty()) it else listOf(Efforts.NONE) + it }
                            for (item in cleaned.distinct()) {
                                val label = if (item == Efforts.NONE) "Off"
                                else item.replaceFirstChar { it.uppercase(Locale.ROOT) }
                                val selected = (effort.isNullOrBlank() && item == Efforts.NONE) || effort == item
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            color = if (selected) palette.accent else palette.textPrimary
                                        )
                                    },
                                    trailingIcon = {
                                        if (selected) {
                                            Icon(Icons.Filled.Check, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                        }
                                    },
                                    onClick = { onPickEffort(item); onDismiss() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuEntryRow(title: String, value: String, onClick: () -> Unit) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 152.dp)
        )
        Spacer(Modifier.width(2.dp))
        Icon(Icons.Filled.ChevronRight, null, tint = palette.textTertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PendingAttachmentThumb(
    attachment: Attachment,
    onRemove: () -> Unit,
    onOpen: (File) -> Unit
) {
    val palette = LocalAtomindPalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val isImage = attachment.kind == "image" || attachment.mimeType.startsWith("image/")
    if (isImage) {
        val file = remember(attachment.path) { File(attachment.path) }
        Box(Modifier.size(64.dp)) {
            AsyncImage(
                model = file,
                contentDescription = attachment.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(SquircleShape(14.dp))
                    .clickable { onOpen(file) }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
    } else if (attachment.isVideoAttachment()) {
        Box(Modifier.size(64.dp)) {
            VideoAttachmentThumb(
                attachment = attachment,
                sizeDp = 64,
                cornerDp = 14,
                onClick = { openAttachmentWithSystem(context, attachment) }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
    } else if (attachment.isAudioAttachment()) {
        AudioAttachmentChip(
            attachment = attachment,
            onClick = { openAttachmentWithSystem(context, attachment) },
            onRemove = onRemove
        )
    } else {
        Surface(
            shape = SquircleShape(14.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(AtomindDimens.hairline, palette.border)
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = attachment.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 120.dp)
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = palette.textTertiary,
                    modifier = Modifier.size(16.dp).clickable(onClick = onRemove)
                )
            }
        }
    }
}

/**
 * Maps a model's display name or id to its clean canonical brand label for the composer placeholder
 * (e.g. "Gemini 4 Neon Pro" -> "Gemini", "gpt-4.1" -> "ChatGPT", "deepseek-v4.1" -> "DeepSeek").
 * Falls back to the trimmed display name (or id) when no known vendor matches.
 */
private fun composerModelBrand(model: ModelInfo): String {
    val raw = "${model.displayName} ${model.id}".lowercase()
    // Ordered from most-specific patterns to broader aliases to avoid false matches.
    val rules: List<Pair<Regex, String>> = listOf(
        // Google
        Regex("gemini|\\bimagen\\b|\\bveo\\b|learnlm") to "Gemini",
        Regex("gemma") to "Gemma",
        // Anthropic
        Regex("claude|opus|sonnet|haiku") to "Claude",
        // OpenAI
        Regex("chatgpt|gpt|codex|\\bo[134](?:[-_\\s]|$)|dall[-_\\s]?e|whisper|sora") to "ChatGPT",
        // DeepSeek
        Regex("deepseek|\\bds[-_\\s]?(?:v\\d|r\\d)") to "DeepSeek",
        // xAI
        Regex("\\bgrok\\b|grok[-_]") to "Grok",
        // Meta
        Regex("\\bllama\\b|llama[-_\\s]?\\d|codellama|meta[-_\\s]?ai") to "Llama",
        // Alibaba / Qwen
        Regex("qwen|tongyi|qwq|qvq|wanx") to "Qwen",
        // ByteDance / Doubao / Seed
        Regex("doubao|seed[-_]?oss|seed[-_\\s]?\\d|seedream|seedance|skylark") to "Doubao",
        // Moonshot / Kimi
        Regex("kimi|moonshot") to "Kimi",
        // Zhipu / GLM
        Regex("chatglm|\\bglm[-_\\s]?\\d|\\bglm\\b|zhipu|cogview|cogvideo") to "GLM",
        // MiniMax
        Regex("minimax|abab[-_\\s]?\\d|hailuo") to "MiniMax",
        // Mistral
        Regex("mistral|mixtral|pixtral|codestral|magistral|devstral") to "Mistral",
        // Cohere
        Regex("cohere|command[-_\\s]?[ar]|aya[-_\\s]?expanse") to "Cohere",
        // Perplexity
        Regex("perplexity|\\bsonar\\b|sonar[-_]") to "Perplexity",
        // Tencent / Hunyuan
        Regex("hunyuan|\\bhy[-_\\s]?\\d|tencent") to "Hunyuan",
        // Baidu / ERNIE
        Regex("ernie|wenxin") to "ERNIE",
        // StepFun
        Regex("stepfun|\\bstep[-_\\s]?[12r]|\\bstep[-_\\s]?flash") to "StepFun",
        // 01.AI / Yi
        Regex("\\byi[-_\\s]?(?:lightning|large|medium|vision|coder|\\d)|01\\.ai") to "Yi",
        // Baichuan
        Regex("baichuan") to "Baichuan",
        // SenseTime
        Regex("sensenova|sensechat") to "SenseNova",
        // iFLYTEK
        Regex("iflytek|spark[-_\\s]?(?:desk|lite|pro|max|ultra|4)") to "Spark",
        // SiliconFlow / Nvidia / Microsoft / Amazon / Apple / AllenAI / IBM
        Regex("nemotron|\\bnvidia\\b") to "Nemotron",
        Regex("\\bphi[-_\\s]?[234]") to "Phi",
        Regex("\\bnova[-_\\s]?(?:pro|lite|micro|premier|sonic|reel)") to "Nova",
        Regex("granite") to "Granite",
        Regex("olmo") to "OLMo",
        Regex("jamba|ai21") to "Jamba",
        Regex("falcon") to "Falcon",
        Regex("hermes") to "Hermes",
        Regex("internlm|internvl") to "InternLM",
        Regex("bigmodel") to "GLM",
        Regex("longcat|meituan") to "LongCat",
        Regex("kling") to "Kling",
        Regex("midjourney") to "Midjourney",
        Regex("flux") to "FLUX",
        Regex("reka") to "Reka",
        Regex("dbrx") to "DBRX",
        Regex("arctic") to "Arctic",
        Regex("wizardlm") to "WizardLM",
        Regex("dolphin") to "Dolphin"
    )
    for ((pattern, brand) in rules) {
        if (pattern.containsMatchIn(raw)) return brand
    }
    return model.displayName.ifBlank { model.id }
}
