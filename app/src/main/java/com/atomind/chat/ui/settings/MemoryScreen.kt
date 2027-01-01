package com.atomind.chat.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atomind.chat.R
import com.atomind.chat.data.store.MemoryEntry
import com.atomind.chat.data.store.MemoryStore
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel
import java.text.DateFormat
import java.util.Date

/**
 * Read-only management page for model-authored agent long-term memory.
 *
 * Users can toggle memory on/off, inspect saved items, delete individual items, or wipe all
 * entries. Manual creation, text editing, and custom memory rule forms are intentionally omitted.
 */
@Composable
fun MemoryScreen(vm: AppViewModel, state: AppUiState) {
    val palette = LocalAtomindPalette.current
    val enabled = state.settings.agentMemoryEnabled
    val memories = state.memories
    var confirmingClear by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<MemoryEntry?>(null) }

    AtomindPage(
        title = stringResource(R.string.settings_memory_title),
        onBack = { vm.back() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 18.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.settings_memory_enabled),
                    subtitle = stringResource(R.string.settings_memory_enabled_hint),
                    checked = enabled,
                    onCheckedChange = { vm.setAgentMemoryEnabled(it) }
                )
                if (memories.isNotEmpty()) {
                    SettingsDivider()
                    DangerRow(
                        text = stringResource(R.string.settings_memory_clear_all),
                        onClick = { confirmingClear = true }
                    )
                }
            }

            if (!enabled) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SquircleShape(AtomindDimens.cardRadius),
                    color = palette.accentSoft,
                    border = BorderStroke(AtomindDimens.hairline, palette.border)
                ) {
                    Text(
                        text = stringResource(R.string.settings_memory_disabled_banner),
                        modifier = Modifier.padding(horizontal = AtomindDimens.gutter, vertical = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_memory_saved_section),
                        color = palette.textTertiary,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 0.6.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_memory_capacity_fmt,
                            memories.size,
                            MemoryStore.MAX_ENTRIES
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }

                if (memories.isEmpty()) {
                    SettingsCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.settings_memory_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.settings_memory_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                } else {
                    SettingsCard {
                        memories.forEachIndexed { index, entry ->
                            MemoryEntryRow(
                                entry = entry,
                                onDelete = { pendingDelete = entry }
                            )
                            if (index < memories.lastIndex) SettingsDivider()
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.settings_memory_footer_note),
                modifier = Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary
            )
        }
    }

    if (confirmingClear) {
        ConfirmDialog(
            title = stringResource(R.string.settings_memory_clear_confirm_title),
            body = stringResource(R.string.settings_memory_clear_confirm_body),
            confirmText = stringResource(R.string.settings_memory_clear_all),
            onConfirm = {
                confirmingClear = false
                vm.clearMemories()
            },
            onDismiss = { confirmingClear = false },
            destructive = true
        )
    }

    pendingDelete?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.settings_memory_delete_confirm_title),
            body = target.content,
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                pendingDelete = null
                vm.deleteMemory(target.id)
            },
            onDismiss = { pendingDelete = null },
            destructive = true
        )
    }
}

@Composable
private fun MemoryEntryRow(entry: MemoryEntry, onDelete: () -> Unit) {
    val palette = LocalAtomindPalette.current
    val categoryLabel = stringResource(memoryCategoryRes(entry.category))
    val dateText = remember(entry.updatedAt) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(entry.updatedAt))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = AtomindDimens.gutter, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(palette.accentSoft, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = categoryLabel,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.accent
                    )
                }
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = entry.content,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary
            )
        }
        Spacer(Modifier.width(4.dp))
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.settings_memory_delete_entry),
                tint = palette.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun memoryCategoryRes(category: String): Int = when (category) {
    "preference" -> R.string.settings_memory_cat_preference
    "profile" -> R.string.settings_memory_cat_profile
    "project" -> R.string.settings_memory_cat_project
    "workflow" -> R.string.settings_memory_cat_workflow
    else -> R.string.settings_memory_cat_other
}