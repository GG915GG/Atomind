package com.atomind.chat.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.atomind.chat.R
import com.atomind.chat.data.skills.SkillEntry
import com.atomind.chat.data.skills.newSkillId
import com.atomind.chat.data.skills.parseSkillMarkdown
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Skills management page: list installed skills, toggle them on/off, create/edit/delete, and
 * import a standard `SKILL.md` file through the system document picker.
 *
 * Pure state-in / callbacks-out: the caller owns persistence (SkillStore) and navigation, so the
 * screen has no dependency on AppViewModel.
 */
@Composable
fun SkillsScreen(
    skills: List<SkillEntry>,
    onBack: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onSave: (SkillEntry) -> Unit,
    onDelete: (String) -> Unit,
    onImportMarkdown: (String, String) -> Unit
) {
    val palette = LocalAtomindPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<SkillEntry?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SkillEntry?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    val markdownPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = displayNameOf(context, uri)
                    val raw = String(readUriBytes(context, uri, 2 * 1024 * 1024), Charsets.UTF_8)
                    fileName to raw
                }
            }
            result.onSuccess { (fileName, raw) ->
                val parsed = parseSkillMarkdown(raw, fileName)
                if (parsed == null) {
                    notice = context.getString(
                        R.string.skills_import_failed_fmt,
                        fileName.ifBlank { "SKILL.md" }
                    )
                } else {
                    notice = context.getString(R.string.skills_import_success_fmt, parsed.name)
                    onImportMarkdown(raw, fileName)
                }
            }.onFailure { e ->
                notice = context.getString(
                    R.string.skills_import_failed_fmt,
                    e.message ?: e.javaClass.simpleName
                )
            }
        }
    }

    AtomindPage(
        title = stringResource(R.string.skills_page_title),
        onBack = onBack,
        actions = {
            TextButton(onClick = { markdownPicker.launch(arrayOf("*/*")) }) {
                Icon(
                    imageVector = Icons.Outlined.FileUpload,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = stringResource(R.string.skills_import_action),
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = { creating = true },
                modifier = Modifier.size(AtomindDimens.iconButton)
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.skills_new_action),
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
                .padding(top = 18.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            notice?.let { message ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SquircleShape(AtomindDimens.cardRadius),
                    color = palette.accentSoft,
                    border = BorderStroke(AtomindDimens.hairline, palette.border)
                ) {
                    Text(
                        text = message,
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
                    SettingsSectionLabel(stringResource(R.string.skills_section_label))
                    Text(
                        text = stringResource(R.string.skills_count_fmt, skills.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }

                if (skills.isEmpty()) {
                    SettingsCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoStories,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.skills_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.skills_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                } else {
                    SettingsCard {
                        skills.forEachIndexed { index, skill ->
                            SkillRow(
                                skill = skill,
                                onToggle = { onToggle(skill.id, it) },
                                onEdit = { editing = skill },
                                onDelete = { pendingDelete = skill }
                            )
                            if (index < skills.lastIndex) SettingsDivider()
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.skills_footer_note),
                modifier = Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary
            )
        }
    }

    if (creating) {
        SkillEditorDialog(
            initial = null,
            onDismiss = { creating = false },
            onSave = { entry ->
                creating = false
                onSave(entry)
            }
        )
    }

    editing?.let { target ->
        val live = skills.firstOrNull { it.id == target.id } ?: target
        SkillEditorDialog(
            initial = live,
            onDismiss = { editing = null },
            onSave = { entry ->
                editing = null
                onSave(entry)
            }
        )
    }

    pendingDelete?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.skills_delete_confirm_title),
            body = stringResource(R.string.skills_delete_confirm_body_fmt, target.name),
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                pendingDelete = null
                onDelete(target.id)
            },
            onDismiss = { pendingDelete = null },
            destructive = true
        )
    }
}

@Composable
private fun SkillRow(
    skill: SkillEntry,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = AtomindDimens.gutter, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onEdit)
                .padding(vertical = 4.dp)
        ) {
            Text(
                text = skill.name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (skill.enabled) palette.textPrimary else palette.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (skill.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = skill.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(
            onClick = onEdit,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = stringResource(R.string.skills_edit_action),
                tint = palette.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.skills_delete_action),
                tint = palette.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
        AtomindSwitch(checked = skill.enabled, onCheckedChange = onToggle)
    }
}

/**
 * Full-screen editor for one skill. [initial] == null creates a brand-new entry.
 * Saving is disabled until both name and Markdown body are non-blank.
 */
@Composable
private fun SkillEditorDialog(
    initial: SkillEntry?,
    onDismiss: () -> Unit,
    onSave: (SkillEntry) -> Unit
) {
    val palette = LocalAtomindPalette.current
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    var content by remember(initial?.id) { mutableStateOf(initial?.content.orEmpty()) }
    val canSave = name.isNotBlank() && content.isNotBlank()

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
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = palette.textSecondary
                        )
                    }
                    Text(
                        text = stringResource(
                            if (initial == null) R.string.skills_new_dialog_title
                            else R.string.skills_edit_dialog_title
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(
                        onClick = {
                            val base = initial ?: SkillEntry(
                                id = newSkillId(),
                                name = "",
                                description = "",
                                content = ""
                            )
                            onSave(
                                base.copy(
                                    name = name.trim(),
                                    description = description.trim(),
                                    content = content.trim(),
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        },
                        enabled = canSave
                    ) {
                        Text(
                            text = stringResource(R.string.action_save),
                            color = if (canSave) palette.accent else palette.textTertiary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                HorizontalDivider(thickness = AtomindDimens.hairline, color = palette.border)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(AtomindDimens.gutter),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AtomindTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.skills_name_label)) },
                        placeholder = { Text(stringResource(R.string.skills_name_placeholder)) },
                        singleLine = true
                    )
                    AtomindTextField(
                        value = description,
                        onValueChange = { description = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.skills_description_label)) },
                        placeholder = { Text(stringResource(R.string.skills_description_placeholder)) },
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4
                    )
                    AtomindTextField(
                        value = content,
                        onValueChange = { content = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.skills_content_label)) },
                        placeholder = { Text(stringResource(R.string.skills_content_placeholder)) },
                        singleLine = false,
                        minLines = 12,
                        maxLines = Int.MAX_VALUE
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ uri helpers */

private fun displayNameOf(context: Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
    return queried?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: ""
}

private fun readUriBytes(context: Context, uri: Uri, maxBytes: Int): ByteArray {
    val stream = context.contentResolver.openInputStream(uri)
        ?: throw IllegalStateException("Cannot open file")
    stream.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw IllegalArgumentException("File too large")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}