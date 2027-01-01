package com.atomind.chat.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalDesignStyle
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import coil.compose.AsyncImage
import java.io.File
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.atomind.chat.R
import com.atomind.chat.data.model.Efforts
import com.atomind.chat.data.model.InputModality
import com.atomind.chat.data.model.ModelInfo
import com.atomind.chat.data.model.ModelSource
import com.atomind.chat.ui.common.AtomindIconButton
import com.atomind.chat.ui.common.AtomindPill
import com.atomind.chat.ui.common.AtomindPrimaryButton
import com.atomind.chat.ui.common.AtomindSectionLabel
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatOptionsSheet(
    state: AppUiState,
    onDismiss: () -> Unit,
    onSavePrompt: (String, Boolean) -> Unit,
    onSaveAsPreset: (String, String) -> Unit,
    canSavePreset: (String) -> Boolean = { it.isNotBlank() },
    /** DeepSeek server-side web tools: only deepseek-flash on api.deepseek.com supports them. */
    canWebSearch: Boolean = false,
    webSearch: Boolean = false,
    onWebSearch: (Boolean) -> Unit = {},
    onAddSystemImage: (Uri) -> Unit = {},
    onRemoveSystemImage: (String) -> Unit = {}
) {
    val palette = LocalAtomindPalette.current
    val conversation = state.conversation ?: return
    val effectivePrompt = conversation.systemPrompt.ifBlank { state.settings.defaultSystemPrompt }
    var prompt by remember(conversation.id) { mutableStateOf(effectivePrompt) }
    var enabled by remember(conversation.id) {
        mutableStateOf(conversation.systemPrompt.isNotBlank() || conversation.systemPromptEnabled)
    }
    var presetName by remember { mutableStateOf("") }
    var showNameField by remember { mutableStateOf(false) }
    val presets = state.settings.systemPromptPresets
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onAddSystemImage(uri)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.sheetBackground,
        contentColor = palette.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.borderStrong) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = stringResource(R.string.edit_system_prompt_title),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(12.dp))

            if (presets.isNotEmpty()) {
                AtomindSectionLabel(stringResource(R.string.settings_prompts))
                presets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { prompt = preset.content; enabled = true }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.prompt_apply_all),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it; enabled = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                placeholder = {
                    Text(
                        stringResource(R.string.edit_system_prompt_hint),
                        color = palette.textTertiary
                    )
                },
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = SquircleShape(AtomindDimens.cardRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surface,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    cursorColor = palette.accent
                )
            )

            Spacer(Modifier.height(8.dp))
            AtomindSectionLabel(stringResource(R.string.system_images))
            if (conversation.systemImages.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    conversation.systemImages.forEach { image ->
                        Box(Modifier.size(72.dp).clip(RoundedCornerShape(12.dp))) {
                            AsyncImage(
                                model = File(image.path),
                                contentDescription = image.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(72.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.scrim)
                                    .clickable { onRemoveSystemImage(image.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Close, null, tint = palette.textPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            TextButton(onClick = { imagePicker.launch("image/*") }) {
                Icon(Icons.Outlined.Add, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_system_image), color = palette.accent)
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.system_prompt_enabled),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onAccent,
                        checkedTrackColor = palette.accent,
                        uncheckedTrackColor = palette.borderStrong
                    )
                )
            }

            if (showNameField) {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.prompt_name), color = palette.textTertiary) },
                    singleLine = true,
                    shape = SquircleShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        cursorColor = palette.accent
                    )
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showNameField = false }) {
                        Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                    }
                    TextButton(
                        onClick = {
                            if (canSavePreset(prompt)) {
                                onSaveAsPreset(presetName.ifBlank { "Preset" }, prompt)
                            }
                            showNameField = false
                            presetName = ""
                        }
                    ) { Text(stringResource(R.string.action_save), color = palette.accent) }
                }
            } else {
                TextButton(onClick = { showNameField = true }) {
                    Icon(Icons.Outlined.Add, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save) + " · " + stringResource(R.string.settings_prompts), color = palette.accent)
                }
            }

            Spacer(Modifier.height(20.dp))
            AtomindPrimaryButton(
                text = stringResource(R.string.action_done),
                onClick = {
                    onSavePrompt(prompt, enabled)
                    onDismiss()
                }
            )
        }
    }
}

/** Attachment source picker (Gemini/AURORA bottom sheet): photo+video merged, camera, file (always enabled), audio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachSheet(
    model: ModelInfo?,
    onDismiss: () -> Unit,
    onPhoto: () -> Unit,
    onCamera: () -> Unit,
    onAudio: () -> Unit,
    onFile: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    val style = LocalDesignStyle.current
    val isAurora = style == DesignStyle.AURORA
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.sheetBackground,
        contentColor = palette.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.borderStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = stringResource(R.string.attach_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp, bottom = 14.dp)
            )
            val canImages = model == null || model.supportsImages
            val canAudio = model == null || model.supportsAudio
            // Files are staged into the conversation's isolated Linux sandbox, so always allow picking them.
            val canFiles = true
            val anyUnsupported = !canImages || !canAudio

            val firstRow = listOf(
                AttachTileData(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = stringResource(R.string.attach_gallery),
                    enabled = canImages,
                    onClick = onPhoto
                ),
                AttachTileData(
                    icon = Icons.Outlined.CameraAlt,
                    label = stringResource(R.string.attach_camera),
                    enabled = canImages,
                    onClick = onCamera
                ),
                AttachTileData(
                    icon = Icons.Outlined.Description,
                    label = stringResource(R.string.attach_file),
                    enabled = canFiles,
                    onClick = onFile
                ),
                AttachTileData(
                    icon = Icons.Outlined.MusicNote,
                    label = stringResource(R.string.attach_audio),
                    enabled = canAudio,
                    onClick = onAudio
                )
            )

            if (isAurora) {
                // Gemini-style flat rounded panel holding the grid.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.surface)
                        .padding(horizontal = 10.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        firstRow.take(2).forEach { item ->
                            AttachGridTile(item, Modifier.weight(1f), isAurora = true, palette = palette)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        firstRow.drop(2).forEach { item ->
                            AttachGridTile(item, Modifier.weight(1f), isAurora = true, palette = palette)
                        }
                    }
                }
            } else {
                // Claude-style rounded cards grid on warm paper.
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        firstRow.take(2).forEach { item ->
                            AttachGridTile(item, Modifier.weight(1f), isAurora = false, palette = palette)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        firstRow.drop(2).forEach { item ->
                            AttachGridTile(item, Modifier.weight(1f), isAurora = false, palette = palette)
                        }
                    }
                }
            }

            if (anyUnsupported) {
                Text(
                    text = stringResource(R.string.attach_model_may_not_support),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    modifier = Modifier.padding(start = 4.dp, top = 12.dp)
                )
            }
        }
    }
}

/**
 * Claude-style floating popup menu anchored directly above the composer's `+` button.
 * Compact vertical list (Camera, Gallery [photo+video], File [always enabled], divider, Audio).
 */
@Composable
fun WarmAttachMenu(
    model: ModelInfo?,
    onDismiss: () -> Unit,
    onTakePhoto: () -> Unit,
    onRecordVideo: () -> Unit,
    onPhoto: () -> Unit,
    onFile: () -> Unit,
    onAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val canImages = model == null || model.supportsImages
    val canVideo = model == null || model.supportsVideo
    val canAudio = model == null || model.supportsAudio
    val menuShape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .width(226.dp)
            .clip(menuShape)
            .background(if (palette.isDark) androidx.compose.ui.graphics.Color(0xFF242424) else palette.sheetBackground)
            .border(0.75.dp, palette.border, menuShape)
            .padding(vertical = 8.dp)
    ) {
        WarmAttachMenuRow(Icons.Outlined.CameraAlt, stringResource(R.string.camera_action_photo), canImages) {
            onDismiss(); onTakePhoto()
        }
        WarmAttachMenuRow(Icons.Outlined.Videocam, stringResource(R.string.camera_action_video), canVideo) {
            onDismiss(); onRecordVideo()
        }
        WarmAttachMenuRow(Icons.Outlined.PhotoLibrary, stringResource(R.string.attach_gallery), canImages) {
            onDismiss(); onPhoto()
        }
        WarmAttachMenuRow(Icons.Outlined.Description, stringResource(R.string.attach_file), true) {
            onDismiss(); onFile()
        }
        HorizontalDivider(
            thickness = AtomindDimens.hairline,
            color = palette.dividerSubtle,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        WarmAttachMenuRow(Icons.Outlined.MusicNote, stringResource(R.string.attach_audio), canAudio) {
            onDismiss(); onAudio()
        }
    }
}

@Composable
private fun WarmAttachMenuRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.textPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class AttachTileData(
    val icon: ImageVector,
    val label: String,
    val enabled: Boolean,
    val onClick: () -> Unit
)

@Composable
private fun AttachGridTile(
    item: AttachTileData,
    modifier: Modifier = Modifier,
    isAurora: Boolean,
    palette: com.atomind.chat.ui.theme.AtomindPalette
) {
    val tileShape = if (isAurora) RoundedCornerShape(18.dp) else SquircleShape(18.dp)
    val iconTint = if (item.enabled) {
        if (isAurora) palette.accent else palette.textPrimary
    } else palette.textTertiary
    val iconBg = if (item.enabled) {
        if (isAurora) palette.accentSoft else palette.surface
    } else palette.surface.copy(alpha = 0.55f)

    Column(
        modifier = modifier
            .alpha(if (item.enabled) 1f else 0.55f)
            .clip(tileShape)
            .background(palette.surfaceElevated)
            .then(
                if (isAurora) Modifier
                else Modifier.border(
                    width = AtomindDimens.hairline,
                    color = palette.border,
                    shape = tileShape
                )
            )
            .clickable(onClick = item.onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (item.enabled) palette.textPrimary else palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/** Full-screen-ish editor used to rewrite a message in place (role-play steering). */
@Composable
fun EditMessageDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val palette = LocalAtomindPalette.current
    var text by remember { mutableStateOf(initialText) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SquircleShape(AtomindDimens.sheetRadius))
                .background(palette.surfaceElevated)
                .padding(18.dp)
        ) {
            Text(stringResource(R.string.chat_edit_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.chat_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 340.dp),
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = SquircleShape(AtomindDimens.cardRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surface,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    cursorColor = palette.accent,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                )
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = { onSave(text.trim()) }) {
                    Text(stringResource(R.string.action_save), color = palette.accent)
                }
            }
        }
    }
}

/** Small helper kept for callers that want the accent-colored dot next to section headers. */
@Composable
fun AccentDot(size: Int = 6) {
    val palette = LocalAtomindPalette.current
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(999.dp)).background(palette.accent))
}
