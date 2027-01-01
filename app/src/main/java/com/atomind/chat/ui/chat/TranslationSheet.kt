package com.atomind.chat.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import com.atomind.chat.R
import com.atomind.chat.data.model.ModelInfo
import com.atomind.chat.data.model.ProviderConfig
import com.atomind.chat.data.translate.TranslateTarget
import com.atomind.chat.data.translate.resolveTranslateTarget
import com.atomind.chat.data.translate.streamTranslate
import com.atomind.chat.ui.common.AtomindIconButton
import com.atomind.chat.ui.common.AtomindPill
import com.atomind.chat.ui.common.AtomindPrimaryButton
import com.atomind.chat.ui.common.AtomindSectionLabel
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Self-contained translation sheet: opens over the chat, streams a translation of [text] through
 * the conversation's own [provider] / [model], and lets the user switch the target language
 * (which cancels the in-flight stream and starts a new one).
 *
 * Nothing here writes to the conversation or the view model: the caller only supplies the source
 * text, the provider/model pair, and a clipboard callback.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationSheet(
    text: String,
    provider: ProviderConfig?,
    model: ModelInfo?,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var target by remember(text) { mutableStateOf(TranslateTarget.AUTO) }
    var translated by remember(text) { mutableStateOf("") }
    var loading by remember(text) { mutableStateOf(false) }
    var error by remember(text) { mutableStateOf<String?>(null) }
    var noModel by remember(text) { mutableStateOf(false) }
    var attempt by remember(text) { mutableIntStateOf(0) }
    var sourceExpanded by remember(text) { mutableStateOf(false) }
    var sourceOverflowed by remember(text) { mutableStateOf(false) }
    var copied by remember(text) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    // Auto-runs on open, on every target switch (old stream is cancelled by the key change),
    // and on manual retry. Leaving the composition cancels the HTTP call as well.
    LaunchedEffect(text, target, provider, model, attempt) {
        translated = ""
        error = null
        val activeProvider = provider
        val activeModel = model
        noModel = activeProvider == null || activeModel == null
        if (activeProvider == null || activeModel == null) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        try {
            streamTranslate(activeProvider, activeModel, text, target).collect { delta ->
                translated += delta
            }
            loading = false
        } catch (cancel: CancellationException) {
            // Key change or sheet dismissal: the next LaunchedEffect owns the loading flag.
            throw cancel
        } catch (e: Exception) {
            error = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            loading = false
        }
    }

    val destination = remember(text, target) { resolveTranslateTarget(text, target) }
    val destinationLabel = when (destination) {
        TranslateTarget.ZH -> stringResource(R.string.translate_target_zh)
        TranslateTarget.EN -> stringResource(R.string.translate_target_en)
        TranslateTarget.JA -> stringResource(R.string.translate_target_ja)
        TranslateTarget.AUTO -> ""
    }
    val canCopy = translated.isNotBlank() && !loading

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.sheetBackground,
        contentColor = palette.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.borderStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(bottom = 24.dp)
        ) {
            // --- header ---
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(SquircleShape(12.dp))
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Translate,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.translate_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                AtomindIconButton(
                    icon = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    size = 34.dp,
                    iconSize = 18.dp,
                    tint = palette.textTertiary
                )
            }

            Spacer(Modifier.height(14.dp))

            // --- target language chips ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val targets = listOf(
                    TranslateTarget.AUTO,
                    TranslateTarget.ZH,
                    TranslateTarget.EN,
                    TranslateTarget.JA
                )
                targets.forEach { option ->
                    val label = when (option) {
                        TranslateTarget.AUTO -> stringResource(R.string.translate_target_auto)
                        TranslateTarget.ZH -> stringResource(R.string.translate_target_zh)
                        TranslateTarget.EN -> stringResource(R.string.translate_target_en)
                        TranslateTarget.JA -> stringResource(R.string.translate_target_ja)
                    }
                    AtomindPill(
                        text = label,
                        onClick = {
                            tap()
                            if (target != option) {
                                copied = false
                                target = option
                            }
                        },
                        selected = target == option
                    )
                }
            }
            if (target == TranslateTarget.AUTO) {
                Text(
                    text = stringResource(R.string.translate_target_auto_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            // --- source (collapsible) ---
            AtomindSectionLabel(stringResource(R.string.translate_source_label))
            SurfaceCard {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    maxLines = if (sourceExpanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result ->
                        if (!sourceExpanded) sourceOverflowed = result.hasVisualOverflow
                    }
                )
                if (sourceOverflowed || sourceExpanded) {
                    Text(
                        text = stringResource(
                            if (sourceExpanded) R.string.translate_collapse else R.string.translate_expand
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { tap(); sourceExpanded = !sourceExpanded }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // --- translation result ---
            Row(verticalAlignment = Alignment.CenterVertically) {
                AtomindSectionLabel(stringResource(R.string.translate_result_label))
                if (destinationLabel.isNotBlank()) {
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = "→ $destinationLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
                    )
                }
            }
            SurfaceCard(minHeight = 92.dp) {
                when {
                    noModel || error != null -> {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = palette.danger,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = if (noModel) {
                                        stringResource(R.string.error_no_model)
                                    } else {
                                        error.orEmpty()
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.danger
                                )
                                if (!noModel) {
                                    TextButton(
                                        onClick = { tap(); attempt++ },
                                        contentPadding = PaddingValues(
                                            horizontal = 0.dp,
                                            vertical = 2.dp
                                        )
                                    ) {
                                        Text(
                                            text = stringResource(R.string.translate_retry),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                    translated.isNotEmpty() -> {
                        MarkdownText(
                            text = translated,
                            color = palette.textPrimary,
                            streaming = loading
                        )
                    }
                    loading -> Unit
                    else -> Text(
                        text = stringResource(R.string.translate_error_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                }
                if (loading) {
                    Row(
                        modifier = Modifier.padding(top = if (translated.isNotEmpty()) 10.dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 1.6.dp,
                            color = palette.accent
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.translate_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // --- footer actions ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AtomindPrimaryButton(
                    text = stringResource(
                        if (copied) R.string.translate_copied else R.string.translate_copy
                    ),
                    onClick = {
                        if (canCopy) {
                            onCopy(translated)
                            copied = true
                        }
                    },
                    enabled = canCopy,
                    modifier = Modifier.weight(1f)
                )
                val secondaryShape = SquircleShape(AtomindDimens.cardRadius)
                Box(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .clip(secondaryShape)
                        .background(palette.surface)
                        .border(AtomindDimens.hairline, palette.border, secondaryShape)
                        .clickable { tap(); onDismiss() }
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.action_close),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textSecondary
                    )
                }
            }
        }
    }
}

/** Rounded card that frames the source preview and the streamed translation. */
@Composable
private fun SurfaceCard(
    minHeight: Dp? = null,
    content: @Composable () -> Unit
) {
    val palette = LocalAtomindPalette.current
    val shape = SquircleShape(AtomindDimens.cardRadius)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (minHeight != null) Modifier.heightIn(min = minHeight) else Modifier)
            .clip(shape)
            .background(palette.surface)
            .border(AtomindDimens.hairline, palette.border, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        content()
    }
}
