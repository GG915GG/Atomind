package com.atomind.chat.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.atomind.chat.R
import com.atomind.chat.data.model.EffortMapping
import com.atomind.chat.data.model.Efforts
import com.atomind.chat.data.model.InputModality
import com.atomind.chat.data.model.ModelInfo
import com.atomind.chat.data.model.ProviderModel
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.LocalDesignStyle
import com.atomind.chat.ui.theme.DesignStyle

private val EDITABLE_MODALITIES = listOf(
    InputModality.TEXT,
    InputModality.IMAGE,
    InputModality.VIDEO,
    InputModality.AUDIO
)

private val EFFORT_PRESET_CHOICES = listOf(
    Efforts.NONE,
    Efforts.MINIMAL,
    Efforts.LOW,
    Efforts.MEDIUM,
    Efforts.HIGH,
    Efforts.XHIGH,
    Efforts.MAX
)

/**
 * Collapsible per-model configuration card matching the desktop reference layout while staying
 * comfortable on a narrow phone screen. Adapts to both WARM and AURORA palettes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderModelCard(
    model: ProviderModel,
    expanded: Boolean,
    resolvedHint: ModelInfo?,
    onToggleExpand: () -> Unit,
    onChange: (ProviderModel) -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    val isAurora = LocalDesignStyle.current == DesignStyle.AURORA
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "modelCardChevron"
    )
    var showReasoningHelp by remember { mutableStateOf(false) }

    val effectiveInputs = model.inputModalities
        ?: resolvedHint?.inputs?.filter { it in EDITABLE_MODALITIES }?.toSet()?.ifEmpty { setOf(InputModality.TEXT) }
        ?: setOf(InputModality.TEXT)
    val effectiveReasoningOn = model.reasoningEnabled
        ?: (resolvedHint?.efforts?.isNotEmpty() == true)
    val cardBg = if (isAurora) palette.surface else palette.surface
    val cardBorder = if (expanded) palette.borderStrong else palette.border

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(AtomindDimens.hairline, cardBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Header: request id | display name | chevron | delete
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompactInputBox(
                value = model.id,
                onValueChange = { onChange(model.copy(id = it)) },
                placeholder = stringResource(R.string.provider_model_request_name),
                modifier = Modifier.weight(1f)
            )
            CompactInputBox(
                value = model.displayName,
                onValueChange = { onChange(model.copy(displayName = it)) },
                placeholder = stringResource(R.string.provider_model_display_name),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(20.dp).rotate(chevronAngle)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Collapsed compact summary line
        AnimatedVisibility(visible = !expanded) {
            val summaryParts = buildList {
                val ctx = model.contextWindow ?: resolvedHint?.contextWindow
                if (ctx != null && ctx > 0) add(formatCompactTokens(ctx))
                model.maxOutputTokens?.takeIf { it > 0 }?.let { add("out ${formatCompactTokens(it)}") }
                val modLabels = buildList {
                    if (InputModality.TEXT in effectiveInputs) add(stringResource(R.string.model_cfg_input_text))
                    if (InputModality.IMAGE in effectiveInputs) add(stringResource(R.string.model_cfg_input_image))
                    if (InputModality.VIDEO in effectiveInputs) add(stringResource(R.string.model_cfg_input_video))
                    if (InputModality.AUDIO in effectiveInputs) add(stringResource(R.string.model_cfg_input_audio))
                }
                if (modLabels.isNotEmpty()) add(modLabels.joinToString(" / "))
                when (model.reasoningEnabled) {
                    true -> add(stringResource(R.string.model_cfg_reasoning_on, model.effortLevels.size))
                    false -> add(stringResource(R.string.model_cfg_reasoning_off))
                    null -> add(stringResource(R.string.model_cfg_reasoning_auto))
                }
            }
            Text(
                text = summaryParts.joinToString("  ·  "),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = palette.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(top = 6.dp, start = 4.dp, end = 4.dp)
            )
        }

        // Expanded configuration body
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150)) + expandVertically(tween(200)),
            exit = fadeOut(tween(110)) + shrinkVertically(tween(160))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Context window & max output tokens
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LabeledCompactField(
                        label = stringResource(R.string.model_cfg_context_window),
                        value = model.contextWindow?.toString().orEmpty(),
                        placeholder = resolvedHint?.contextWindow?.toString() ?: "128000",
                        keyboardType = KeyboardType.Number,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(9)
                            onChange(model.copy(contextWindow = digits.toIntOrNull()))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    LabeledCompactField(
                        label = stringResource(R.string.model_cfg_max_output),
                        value = model.maxOutputTokens?.toString().orEmpty(),
                        placeholder = resolvedHint?.maxOutputTokens?.toString() ?: "65536",
                        keyboardType = KeyboardType.Number,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(9)
                            onChange(model.copy(maxOutputTokens = digits.toIntOrNull()))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Input modalities: Text / Image / Video / Audio
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.model_cfg_inputs),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EDITABLE_MODALITIES.forEach { modality ->
                            val checked = modality in effectiveInputs
                            CompactCheckItem(
                                label = modalityLabel(modality),
                                checked = checked,
                                onToggle = {
                                    val next = effectiveInputs.toMutableSet()
                                    if (checked) {
                                        if (modality != InputModality.TEXT || next.size > 1) {
                                            next.remove(modality)
                                        }
                                    } else {
                                        next.add(modality)
                                    }
                                    onChange(model.copy(inputModalities = next))
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = AtomindDimens.hairline, color = palette.dividerSubtle)

                // Reasoning levels switch + help
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.model_cfg_reasoning),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Outlined.HelpOutline,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { showReasoningHelp = true }
                    )
                    Spacer(Modifier.weight(1f))
                    Switch(
                        checked = effectiveReasoningOn,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val seeded = model.effortLevels.ifEmpty { Efforts.defaultMappings() }
                                onChange(model.copy(reasoningEnabled = true, effortLevels = seeded))
                            } else {
                                onChange(model.copy(reasoningEnabled = false))
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.onAccent,
                            checkedTrackColor = palette.accent,
                            uncheckedThumbColor = palette.textSecondary,
                            uncheckedTrackColor = palette.surfaceSunken,
                            uncheckedBorderColor = palette.borderStrong
                        )
                    )
                }

                // Effort level <-> API value table
                AnimatedVisibility(visible = effectiveReasoningOn) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.model_cfg_effort_level),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                                modifier = Modifier.weight(0.95f)
                            )
                            Text(
                                text = stringResource(R.string.model_cfg_effort_value),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                                modifier = Modifier.weight(1.05f)
                            )
                            Spacer(Modifier.width(30.dp))
                        }

                        val rows = model.effortLevels
                        rows.forEachIndexed { rowIndex, mapping ->
                            EffortMappingRow(
                                mapping = mapping,
                                onChange = { updated ->
                                    val next = rows.mapIndexed { i, item -> if (i == rowIndex) updated else item }
                                    onChange(model.copy(reasoningEnabled = true, effortLevels = next))
                                },
                                onDelete = {
                                    val next = rows.filterIndexed { i, _ -> i != rowIndex }
                                    onChange(model.copy(reasoningEnabled = true, effortLevels = next))
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val used = rows.map { it.id.lowercase() }.toSet()
                                    val candidate = Efforts.defaultCustomEfforts.firstOrNull { it !in used }
                                        ?: EFFORT_PRESET_CHOICES.firstOrNull { it !in used }
                                        ?: Efforts.HIGH
                                    onChange(
                                        model.copy(
                                            reasoningEnabled = true,
                                            effortLevels = rows + EffortMapping(candidate, candidate)
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(AtomindDimens.hairline, palette.borderStrong),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.model_cfg_add_effort),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textPrimary
                                )
                            }
                            TextButton(
                                onClick = {
                                    onChange(
                                        model.copy(
                                            reasoningEnabled = true,
                                            effortLevels = Efforts.defaultMappings()
                                        )
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.model_cfg_fill_defaults),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.accent
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReasoningHelp) {
        AlertDialog(
            onDismissRequest = { showReasoningHelp = false },
            containerColor = palette.surfaceElevated,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text(stringResource(R.string.model_cfg_reasoning)) },
            text = { Text(stringResource(R.string.model_cfg_reasoning_help)) },
            confirmButton = {
                TextButton(onClick = { showReasoningHelp = false }) {
                    Text(stringResource(R.string.action_ok), color = palette.accent)
                }
            }
        )
    }
}

@Composable
private fun EffortMappingRow(
    mapping: EffortMapping,
    onChange: (EffortMapping) -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(0.95f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceSunken)
                    .border(AtomindDimens.hairline, palette.borderStrong, RoundedCornerShape(10.dp))
                    .clickable { menuExpanded = true }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = mapping.id.ifBlank { Efforts.LOW },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = palette.surfaceElevated
            ) {
                EFFORT_PRESET_CHOICES.forEach { choice ->
                    val selected = choice.equals(mapping.id, ignoreCase = true)
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = choice,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (selected) palette.accent else palette.textPrimary
                            )
                        },
                        trailingIcon = if (selected) {
                            { Icon(Icons.Filled.Check, null, tint = palette.accent, modifier = Modifier.size(16.dp)) }
                        } else null,
                        onClick = {
                            menuExpanded = false
                            val syncApi = mapping.apiValue.isBlank() || mapping.apiValue.equals(mapping.id, ignoreCase = true)
                            onChange(mapping.copy(id = choice, apiValue = if (syncApi) choice else mapping.apiValue))
                        }
                    )
                }
            }
        }
        CompactInputBox(
            value = mapping.apiValue,
            onValueChange = { onChange(mapping.copy(apiValue = it)) },
            placeholder = mapping.id.ifBlank { "low" },
            modifier = Modifier.weight(1.05f)
        )
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun LabeledCompactField(
    label: String,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        CompactInputBox(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            keyboardType = keyboardType,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CompactInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val palette = LocalAtomindPalette.current
    var focused by remember { mutableStateOf(false) }
    val borderColor = if (focused) palette.accent else palette.borderStrong
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceSunken)
            .border(if (focused) 1.dp else AtomindDimens.hairline, borderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) leadingIcon()
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        color = palette.textPrimary
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused }
                )
            }
            if (trailingIcon != null) trailingIcon()
        }
    }
}

@Composable
private fun CompactCheckItem(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        RoundedCheckSquare(checked = checked)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = if (checked) palette.textPrimary else palette.textSecondary
        )
    }
}

@Composable
private fun RoundedCheckSquare(checked: Boolean) {
    val palette = LocalAtomindPalette.current
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(shape)
            .background(if (checked) palette.accent else Color.Transparent)
            .border(
                width = if (checked) 0.dp else 1.25.dp,
                color = if (checked) Color.Transparent else palette.textTertiary,
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = palette.onAccent,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

/**
 * Multi-select modal for choosing which fetched provider models belong in the local model list.
 * Matches the reference dialog: title + close, description, search + Select All, scrollable
 * checkbox list, Cancel / Update list.
 */
@Composable
internal fun ModelPickerDialog(
    availableModels: List<ModelInfo>,
    initialSelectedIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<ModelInfo>) -> Unit
) {
    val palette = LocalAtomindPalette.current
    var query by remember { mutableStateOf("") }
    var selectedIds by remember(availableModels) {
        mutableStateOf(initialSelectedIds)
    }
    val filtered = remember(availableModels, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) availableModels
        else availableModels.filter {
            it.id.lowercase().contains(q) || it.displayName.lowercase().contains(q)
        }
    }
    val allFilteredSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(AtomindDimens.hairline, palette.borderStrong),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.model_picker_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.model_picker_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(14.dp))

                // Search + Select all
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactInputBox(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(R.string.model_picker_search),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .clickable { query = "" }
                                )
                            }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            val ids = filtered.map { it.id }.toSet()
                            selectedIds = if (allFilteredSelected) selectedIds - ids else selectedIds + ids
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (allFilteredSelected) R.string.model_picker_deselect_all
                                else R.string.model_picker_select_all
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textPrimary
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.model_picker_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textTertiary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(filtered, key = { it.id }) { info ->
                            val checked = info.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (checked) palette.accentSoft.copy(alpha = 0.35f) else Color.Transparent)
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - info.id else selectedIds + info.id
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                RoundedCheckSquare(checked = checked)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = info.id,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal
                                        ),
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (info.displayName.isNotBlank() && info.displayName != info.id) {
                                        Text(
                                            text = info.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                info.contextWindow?.takeIf { it > 0 }?.let { ctx ->
                                    Text(
                                        text = formatCompactTokens(ctx),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textTertiary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(AtomindDimens.hairline, palette.borderStrong)
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = palette.textPrimary
                        )
                    }
                    Button(
                        onClick = {
                            val picked = availableModels.filter { it.id in selectedIds }
                            onConfirm(picked)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        )
                    ) {
                        val count = selectedIds.size
                        Text(
                            text = stringResource(R.string.model_picker_update) +
                                if (count > 0) " ($count)" else ""
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun modalityLabel(modality: InputModality): String = when (modality) {
    InputModality.TEXT -> stringResource(R.string.model_cfg_input_text)
    InputModality.IMAGE -> stringResource(R.string.model_cfg_input_image)
    InputModality.VIDEO -> stringResource(R.string.model_cfg_input_video)
    InputModality.AUDIO -> stringResource(R.string.model_cfg_input_audio)
    InputModality.PDF -> "PDF"
    InputModality.FILE -> "File"
}

internal fun formatCompactTokens(tokens: Int): String = when {
    tokens >= 1_000_000 -> {
        val m = tokens / 1_000_000.0
        if (m == m.toLong().toDouble()) "${m.toLong()}M" else "${String.format(java.util.Locale.ROOT, "%.1f", m)}M"
    }
    tokens >= 1_000 -> "${tokens / 1_000}K"
    else -> tokens.toString()
}