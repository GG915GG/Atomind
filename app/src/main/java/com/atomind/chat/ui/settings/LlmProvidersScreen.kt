package com.atomind.chat.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atomind.chat.R
import com.atomind.chat.data.model.ProviderConfig
import com.atomind.chat.data.provider.PresetCategory
import com.atomind.chat.data.provider.ProviderPreset
import com.atomind.chat.data.provider.ProviderRegistry
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

/**
 * Provider list: tap a row to edit, add from the categorized preset catalogue (also shown
 * inline when empty or below configured providers), and delete with confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LlmProvidersScreen(vm: AppViewModel, state: AppUiState) {
    val palette = LocalAtomindPalette.current
    var showPresets by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ProviderConfig?>(null) }
    val providers = state.settings.providers

    AtomindPage(
        title = stringResource(R.string.llm_providers_title),
        onBack = { vm.back() },
        actions = {
            IconButton(
                onClick = { showPresets = true },
                modifier = Modifier.size(AtomindDimens.iconButton)
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.action_add),
                    tint = palette.textPrimary
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 6.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (providers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionLabel(stringResource(R.string.providers_configured_section))
                    SettingsCard {
                        providers.forEachIndexed { index, provider ->
                            if (index > 0) SettingsDivider()
                            ProviderRow(
                                provider = provider,
                                modelCount = state.modelsByProvider[provider.id]?.size ?: 0,
                                active = state.settings.activeProviderId == provider.id,
                                listed = vm.isChatProvider(provider.id),
                                onClick = { vm.startEditProvider(provider.id) },
                                onToggleListed = { vm.toggleChatProvider(provider.id) },
                                onDelete = { pendingDelete = provider }
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = SquircleShape(AtomindDimens.cardRadius),
                    color = palette.surface,
                    border = BorderStroke(AtomindDimens.hairline, palette.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(R.string.providers_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Direct inline preset catalogue so users can pick any mainstream provider in one tap.
            PresetCatalogSection(
                existingPresetIds = providers.mapNotNull { it.presetId }.toSet(),
                onPickPreset = { preset -> vm.startAddProvider(preset.id) }
            )
        }
    }

    if (showPresets) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPresets = false },
            sheetState = sheetState,
            containerColor = palette.surfaceElevated,
            contentColor = palette.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AtomindDimens.gutter)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.provider_preset),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                PresetCatalogSection(
                    existingPresetIds = providers.mapNotNull { it.presetId }.toSet(),
                    onPickPreset = { preset ->
                        showPresets = false
                        vm.startAddProvider(preset.id)
                    },
                    showHeader = false
                )
            }
        }
    }

    pendingDelete?.let { provider ->
        ConfirmDialog(
            title = stringResource(R.string.providers_delete_title),
            body = stringResource(R.string.providers_delete_body),
            confirmText = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                vm.deleteProvider(provider.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
internal fun PresetCatalogSection(
    existingPresetIds: Set<String>,
    onPickPreset: (ProviderPreset) -> Unit,
    showHeader: Boolean = true
) {
    val palette = LocalAtomindPalette.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<PresetCategory?>(PresetCategory.RECOMMENDED) }
    val trimmedQuery = query.trim().lowercase()

    val categories = remember {
        listOf(
            null,
            PresetCategory.RECOMMENDED,
            PresetCategory.INTERNATIONAL,
            PresetCategory.CHINA,
            PresetCategory.LOCAL,
            PresetCategory.CUSTOM
        )
    }

    val filtered = remember(trimmedQuery, selectedCategory) {
        val pool = when {
            trimmedQuery.isNotEmpty() -> ProviderRegistry.presets
            selectedCategory == null -> ProviderRegistry.presets
            else -> ProviderRegistry.presetsFor(selectedCategory!!)
        }
        if (trimmedQuery.isEmpty()) pool
        else pool.filter { preset ->
            preset.name.lowercase().contains(trimmedQuery) ||
                preset.id.lowercase().contains(trimmedQuery) ||
                preset.baseUrl.lowercase().contains(trimmedQuery) ||
                preset.searchAliases.any { it.lowercase().contains(trimmedQuery) } ||
                preset.defaultModels.any { it.lowercase().contains(trimmedQuery) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showHeader) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SettingsSectionLabel(stringResource(R.string.providers_preset_catalog_title))
                Text(
                    text = stringResource(R.string.providers_preset_count_fmt, ProviderRegistry.presets.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
            }
        }

        // Compact search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(SquircleShape(14.dp))
                .background(palette.surfaceSunken)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(18.dp)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.providers_preset_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { query = "" },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = palette.textTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Category filter chips
        if (trimmedQuery.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { category ->
                    val selected = category == selectedCategory
                    PresetCategoryChip(
                        label = stringResource(presetCategoryLabelRes(category)),
                        selected = selected,
                        onClick = { selectedCategory = category }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.providers_preset_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textTertiary
                )
            }
        } else {
            SettingsCard {
                filtered.forEachIndexed { index, preset ->
                    if (index > 0) SettingsDivider()
                    PresetRow(
                        preset = preset,
                        added = preset.id in existingPresetIds,
                        onClick = { onPickPreset(preset) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetCategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    val bg by animateColorAsState(
        targetValue = if (selected) palette.accent else palette.surfaceSunken,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "presetChipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) palette.onAccent else palette.textSecondary,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "presetChipFg"
    )
    Box(
        modifier = Modifier
            .clip(SquircleShape(AtomindDimens.chipRadius))
            .background(bg)
            .clickable { tap(); onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun presetCategoryLabelRes(category: PresetCategory?): Int = when (category) {
    null -> R.string.providers_cat_all
    PresetCategory.RECOMMENDED -> R.string.providers_cat_recommended
    PresetCategory.INTERNATIONAL -> R.string.providers_cat_international
    PresetCategory.CHINA -> R.string.providers_cat_china
    PresetCategory.LOCAL -> R.string.providers_cat_local
    PresetCategory.CUSTOM -> R.string.providers_cat_custom
}

@Composable
private fun ProviderRow(
    provider: ProviderConfig,
    modelCount: Int,
    active: Boolean,
    listed: Boolean,
    onClick: () -> Unit,
    onToggleListed: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(start = AtomindDimens.gutter, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (active) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TagPill(protocolDisplayName(provider.protocol))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (modelCount > 0) stringResource(R.string.providers_models_fmt, modelCount) else provider.baseUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Checkbox(
            checked = listed,
            onCheckedChange = { onToggleListed() },
            colors = CheckboxDefaults.colors(
                checkedColor = palette.accent,
                uncheckedColor = palette.textTertiary
            )
        )
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(AtomindDimens.iconButton)
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = stringResource(R.string.action_delete),
                tint = palette.textTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PresetRow(
    preset: ProviderPreset,
    added: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { tap(); onClick() }
            .padding(horizontal = AtomindDimens.gutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (added) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (preset.urlPlaceholder && preset.baseUrl == "https://") {
                    stringResource(R.string.providers_preset_custom_url_hint)
                } else {
                    preset.baseUrl.removePrefix("https://").removePrefix("http://")
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (preset.defaultModels.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = preset.defaultModels.take(2).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TagPill(protocolDisplayName(preset.protocol))
            if (!preset.needsKey) {
                Text(
                    text = stringResource(R.string.providers_preset_no_key),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = palette.success
                )
            }
        }
    }
}
