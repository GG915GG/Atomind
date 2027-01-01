package com.atomind.chat.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.atomind.chat.R
import com.atomind.chat.data.model.Protocol
import com.atomind.chat.ui.theme.AccentKey
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.common.AtomindTopBar
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AtomindDimens
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/**
 * Shared building blocks for the settings package.
 *
 * Everything here is deliberately built only from stable Compose Material 3 APIs (no
 * ExperimentalMaterial3Api, no FlowRow, no ModalBottomSheet) and reads every color from
 * [LocalAtomindPalette] so light / dark / accent switching stays consistent.
 */

/* ------------------------------------------------------------------ page shell */

/**
 * Full-screen page shell: status-bar inset, 56.dp custom top bar, optional 1.dp divider, then the
 * content box (which each screen scrolls on its own).
 */
@Composable
internal fun AtomindPage(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
        Column(modifier = Modifier.statusBarsPadding()) {
            AtomindTopBar(title = title, onBack = onBack, actions = actions)
            HorizontalDivider(thickness = AtomindDimens.hairline, color = palette.border)
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            content()
        }
    }
}


/* ------------------------------------------------------------------ group pieces */

/** Tiny uppercase-ish group caption above a card. */
@Composable
internal fun SettingsSectionLabel(text: String, modifier: Modifier = Modifier) {
    val palette = LocalAtomindPalette.current
    Text(
        text = text,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp),
        color = palette.textTertiary,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp,
        fontWeight = FontWeight.Medium
    )
}

/** A rounded grouped card that holds rows separated by [SettingsDivider]. */
@Composable
internal fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAtomindPalette.current
    val shape = SquircleShape(AtomindDimens.cardRadius)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = palette.surface,
        border = BorderStroke(AtomindDimens.hairline, palette.border)
    ) {
        Column(content = content)
    }
}

/** 1.dp inset separator between rows of a [SettingsCard]. */
@Composable
internal fun SettingsDivider() {
    val palette = LocalAtomindPalette.current
    HorizontalDivider(
        modifier = Modifier.padding(start = AtomindDimens.gutter),
        thickness = AtomindDimens.hairline,
        color = palette.border
    )
}

/**
 * Generic settings row. When [onClick] is set the whole row is clickable; [trailing] can hold a
 * switch, a chevron, a value label…
 */
@Composable
internal fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = AtomindDimens.gutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = trailing
        )
    }
}

/** Settings row with a right-aligned chevron, used for entries that open another screen. */
@Composable
internal fun NavRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    val palette = LocalAtomindPalette.current
    SettingsRow(
        title = title,
        subtitle = subtitle,
        onClick = onClick,
        trailing = {
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    )
}

/** Settings row with a themed switch. */
@Composable
internal fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        onClick = { onCheckedChange(!checked) },
        trailing = { AtomindSwitch(checked = checked, onCheckedChange = onCheckedChange) }
    )
}

/** Destructive row (delete / wipe data). */
@Composable
internal fun DangerRow(text: String, onClick: () -> Unit) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = AtomindDimens.gutter, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.Delete,
            contentDescription = null,
            tint = palette.danger,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = palette.danger
        )
    }
}

/* ------------------------------------------------------------------ controls */

@Composable
internal fun AtomindSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val palette = LocalAtomindPalette.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = palette.onAccent,
            checkedTrackColor = palette.accent,
            checkedBorderColor = palette.accent,
            uncheckedThumbColor = palette.textSecondary,
            uncheckedTrackColor = palette.surfaceSunken,
            uncheckedBorderColor = palette.borderStrong
        )
    )
}

/** Segmented control for 2–4 short options (theme picker). */
@Composable
internal fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    ThemeSlider(options = options, selectedIndex = selectedIndex, onSelect = onSelect, modifier = modifier)
}

/** Grid of selectable chips (2×2 language / protocol pickers). */
@Composable
internal fun ChoiceChips(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 2
) {
    val palette = LocalAtomindPalette.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(columns).forEachIndexed { rowIndex, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEachIndexed { columnIndex, label ->
                    val index = rowIndex * columns + columnIndex
                    val selected = index == selectedIndex
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(shape)
                            .background(if (selected) palette.accentSoft else palette.surfaceSunken)
                            .border(
                                width = 1.dp,
                                color = if (selected) palette.accent else palette.border,
                                shape = shape
                            )
                            .clickable { onSelect(index) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) palette.accent else palette.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}


/**
 * Segmented slider used for the light/dark theme switch: a pill thumb slides between the three
 * stops (and follows the finger while dragging) instead of the colour jumping instantly.
 */
@Composable
internal fun ThemeSlider(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val density = LocalDensity.current
    val count = options.size.coerceAtLeast(1)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(AtomindDimens.chipRadius))
            .background(palette.surfaceSunken)
            .padding(4.dp)
    ) {
        val trackPx = with(density) { maxWidth.toPx() }
        val thumbPx = trackPx / count
        val maxOffset = (trackPx - thumbPx).coerceAtLeast(1f)
        val target = (thumbPx * selectedIndex).coerceIn(0f, maxOffset)
        val offsetPx by animateFloatAsState(
            targetValue = target,
            animationSpec = AtomindMotion.spatialFast(),
            label = "themeThumb"
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetPx.roundToInt(), 0) }
                .width(maxWidth / count)
                .fillMaxHeight()
                .clip(RoundedCornerShape(AtomindDimens.chipRadius))
                .background(palette.surfaceElevated)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (index == selectedIndex) palette.textPrimary else palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (index == selectedIndex) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

    }
}

/** 8 accent swatches laid out as a 4×2 grid, with a check mark on the selected one. */
@Composable
internal fun AccentSwatches(
    selected: AccentKey,
    onSelect: (AccentKey) -> Unit,
    modifier: Modifier = Modifier,
    onSelectAt: ((AccentKey, Offset) -> Unit)? = null
) {
    val palette = LocalAtomindPalette.current
    Column(modifier = modifier.fillMaxWidth()) {
        AccentKey.entries.chunked(4).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    val swatch = Color(if (palette.isDark) key.dark else key.light)
                    val isSelected = key == selected
                    val label = accentLabel(key)
                    var center by remember(key) { mutableStateOf(Offset.Zero) }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .semantics { contentDescription = label }
                            .onGloballyPositioned { center = it.boundsInRoot().center }
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onSelectAt?.invoke(key, center) ?: onSelect(key) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) {
                                        palette.textPrimary
                                    } else {
                                        palette.borderStrong
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = if (swatch.luminance() > 0.55f) Color.Black else Color.White,
                                    modifier = Modifier.size(24.dp)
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
private fun accentLabel(key: AccentKey): String = stringResource(
    when (key) {
        AccentKey.GREEN -> R.string.accent_green
        AccentKey.BLUE -> R.string.accent_blue
        AccentKey.PURPLE -> R.string.accent_purple
        AccentKey.ROSE -> R.string.accent_rose
        AccentKey.ORANGE -> R.string.accent_orange
        AccentKey.TEAL -> R.string.accent_teal
        AccentKey.GOLD -> R.string.accent_gold
        AccentKey.GRAPHITE -> R.string.accent_graphite
    }
)

/* ------------------------------------------------------------------ buttons */

@Composable
internal fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val palette = LocalAtomindPalette.current
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(AtomindDimens.fieldRadius),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.accent,
            contentColor = palette.onAccent,
            disabledContainerColor = palette.accent.copy(alpha = 0.4f),
            disabledContentColor = palette.onAccent.copy(alpha = 0.7f)
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val palette = LocalAtomindPalette.current
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(AtomindDimens.fieldRadius),
        border = BorderStroke(AtomindDimens.hairline, palette.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = palette.textPrimary,
            disabledContentColor = palette.textTertiary
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
}

/* ------------------------------------------------------------------ text input */

/**
 * Themed single/multi-line text field. Call sites own the width via [modifier] (the field does not
 * force `fillMaxWidth`). Supporting / error text is rendered by the caller with [FieldHint] so
 * every hint can pick its own color.
 */
@Composable
internal fun AtomindTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    enabled: Boolean = true
) {
    val palette = LocalAtomindPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
        label = label,
        placeholder = placeholder,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        enabled = enabled,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.borderStrong,
            disabledBorderColor = palette.border,
            errorBorderColor = palette.danger,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            disabledTextColor = palette.textTertiary,
            errorTextColor = palette.textPrimary,
            focusedContainerColor = palette.surface,
            unfocusedContainerColor = palette.surface,
            disabledContainerColor = palette.surface,
            errorContainerColor = palette.surface,
            cursorColor = palette.accent,
            focusedLabelColor = palette.accent,
            unfocusedLabelColor = palette.textSecondary,
            errorLabelColor = palette.danger
        )
    )
}

/** Small caption under a field; `danger = true` for validation errors. */
@Composable
internal fun FieldHint(text: String, danger: Boolean = false) {
    val palette = LocalAtomindPalette.current
    Text(
        text = text,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = if (danger) palette.danger else palette.textTertiary
    )
}

/* ------------------------------------------------------------------ misc */

/** Small pill showing a protocol / tag. */
@Composable
internal fun TagPill(text: String, modifier: Modifier = Modifier) {
    val palette = LocalAtomindPalette.current
    Text(
        text = text,
        modifier = modifier
            .clip(RoundedCornerShape(AtomindDimens.chipRadius))
            .background(palette.accentSoft)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        color = palette.accent,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Human-readable name of a wire protocol (protocol_* strings). */
@Composable
internal fun protocolDisplayName(protocol: Protocol): String = when (protocol) {
    Protocol.OPENAI_CHAT -> stringResource(R.string.protocol_openai_chat)
    Protocol.OPENAI_RESPONSES -> stringResource(R.string.protocol_openai_responses)
    Protocol.ANTHROPIC -> stringResource(R.string.protocol_anthropic)
    Protocol.GEMINI -> stringResource(R.string.protocol_gemini)
}

/** Centered empty-state block with an icon, a short body and an optional action button. */
@Composable
internal fun EmptyState(
    icon: @Composable () -> Unit,
    body: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = LocalAtomindPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(Modifier.height(16.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center
        )
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(AtomindDimens.fieldRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(text = actionText, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/* ------------------------------------------------------------------ dialogs */

@Composable
internal fun ConfirmDialog(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    dismissText: String = stringResource(R.string.action_cancel)
) {
    val palette = LocalAtomindPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.sheetBackground,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        shape = SquircleShape(AtomindDimens.sheetRadius),
        title = {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Text(text = body, style = MaterialTheme.typography.bodyMedium)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmText,
                    color = if (destructive) palette.danger else palette.accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = dismissText, color = palette.textSecondary)
            }
        }
    )
}

/** Full-screen multi-line editor (used for the global default system prompt). */
@Composable
internal fun FullScreenTextDialog(
    title: String,
    initialText: String,
    hint: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val palette = LocalAtomindPalette.current
    var text by remember(initialText) { mutableStateOf(initialText) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = palette.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(AtomindDimens.iconButton)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = palette.textPrimary
                        )
                    }
                    Text(
                        text = title,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = { onSave(text) }) {
                        Text(
                            text = stringResource(R.string.action_save),
                            color = palette.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                HorizontalDivider(thickness = AtomindDimens.hairline, color = palette.border)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(AtomindDimens.gutter),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                    placeholder = {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textTertiary
                        )
                    },
                    shape = RoundedCornerShape(AtomindDimens.cardRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.borderStrong,
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface,
                        cursorColor = palette.accent,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    )
                )
            }
        }
    }
}