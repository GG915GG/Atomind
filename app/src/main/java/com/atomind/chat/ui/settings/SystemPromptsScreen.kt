package com.atomind.chat.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.atomind.chat.R
import com.atomind.chat.data.model.SystemPromptPreset
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

/**
 * System prompt settings: the global default prompt (template variables supported) plus the
 * reusable presets list. The default-prompt editor used to live on ChatSettingsScreen; it was
 * merged here so both the default and the presets are managed on one page.
 */
@Composable
fun SystemPromptsScreen(vm: AppViewModel, state: AppUiState) {
    val palette = LocalAtomindPalette.current
    var editingDefault by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SystemPromptPreset?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SystemPromptPreset?>(null) }
    val presets = state.settings.systemPromptPresets
    val defaultPrompt = state.settings.defaultSystemPrompt

    AtomindPage(
        title = stringResource(R.string.prompts_page_title),
        onBack = { vm.back() },
        actions = {
            IconButton(
                onClick = { creating = true },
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
                .padding(top = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Global default system prompt: shown as a preview card, edited in a full-screen dialog.
            SettingsCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingDefault = true }
                        .padding(horizontal = AtomindDimens.gutter, vertical = 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.settings_default_prompt),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.action_edit),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = defaultPrompt.ifBlank { stringResource(R.string.prompt_default_unset) },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (defaultPrompt.isBlank()) palette.textTertiary else palette.textSecondary,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.prompt_vars_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            SettingsSectionLabel(stringResource(R.string.prompts_title))
            if (presets.isEmpty()) {
                SettingsCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AtomindDimens.gutter, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.prompts_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        Box2(text = stringResource(R.string.action_add), onClick = { creating = true })
                    }
                }
            } else {
                presets.forEach { preset ->
                    PromptCard(
                        preset = preset,
                        onClick = { editing = preset },
                        onApply = { vm.setDefaultSystemPrompt(preset.content) },
                        onDelete = { pendingDelete = preset }
                    )
                }
            }
        }
    }

    if (editingDefault) {
        FullScreenTextDialog(
            title = stringResource(R.string.settings_default_prompt),
            initialText = defaultPrompt,
            hint = stringResource(R.string.chat_system_prompt),
            onDismiss = { editingDefault = false },
            onSave = {
                vm.setDefaultSystemPrompt(it)
                editingDefault = false
            }
        )
    }
    if (creating) {
        PresetEditor(
            preset = null,
            onDismiss = { creating = false },
            onSave = { name, content ->
                vm.addPromptPreset(name, content)
                creating = false
            }
        )
    }
    editing?.let { preset ->
        PresetEditor(
            preset = preset,
            onDismiss = { editing = null },
            onSave = { name, content ->
                vm.updatePromptPreset(preset.id, name, content)
                editing = null
            }
        )
    }
    pendingDelete?.let { preset ->
        ConfirmDialog(
            title = stringResource(R.string.action_delete),
            body = preset.name,
            confirmText = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                vm.deletePromptPreset(preset.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun PromptCard(
    preset: SystemPromptPreset,
    onClick: () -> Unit,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AtomindDimens.cardRadius))
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = AtomindDimens.gutter, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = preset.name,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(AtomindDimens.iconButton)) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = palette.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = preset.content,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box2(text = stringResource(R.string.prompt_apply_all), onClick = onApply)
            Box2(text = stringResource(R.string.action_edit), onClick = onClick)
        }
    }
}

@Composable
private fun Box2(text: String, onClick: () -> Unit) {
    val palette = LocalAtomindPalette.current
    Text(
        text = text,
        modifier = Modifier
            .clip(RoundedCornerShape(AtomindDimens.chipRadius))
            .background(palette.surfaceSunken)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        color = palette.accent,
        fontSize = 12.dp.value.let { _ -> MaterialTheme.typography.labelMedium.fontSize },
        style = MaterialTheme.typography.labelMedium
    )
}

/** Full-screen editor for one preset (name + prompt body). */
@Composable
private fun PresetEditor(
    preset: SystemPromptPreset?,
    onDismiss: () -> Unit,
    onSave: (name: String, content: String) -> Unit
) {
    val palette = LocalAtomindPalette.current
    var name by remember(preset?.id) { mutableStateOf(preset?.name.orEmpty()) }
    var content by remember(preset?.id) { mutableStateOf(preset?.content.orEmpty()) }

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
                    IconButton(onClick = onDismiss, modifier = Modifier.size(AtomindDimens.iconButton)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = palette.textPrimary
                        )
                    }
                    Text(
                        text = stringResource(if (preset == null) R.string.prompt_new else R.string.prompt_edit),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = AtomindDimens.gutter)
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AtomindTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.prompt_name)) },
                        singleLine = true
                    )
                    AtomindTextField(
                        value = content,
                        onValueChange = { content = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(min = 200.dp),
                        label = { Text(stringResource(R.string.prompt_content)) },
                        singleLine = false,
                        minLines = 10
                    )
                }
                PrimaryButton(
                    text = stringResource(R.string.action_save),
                    onClick = { onSave(name.trim().ifBlank { "Preset" }, content) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AtomindDimens.gutter, vertical = 16.dp)
                )
            }
        }
    }
}
