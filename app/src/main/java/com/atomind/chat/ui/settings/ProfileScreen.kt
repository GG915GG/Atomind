package com.atomind.chat.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.atomind.chat.R
import com.atomind.chat.ui.common.UserAvatar
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

/**
 * Dedicated profile page: local avatar upload/remove, nickname and persona.
 *
 * The avatar is copied into app-private storage (filesDir/avatars/user_avatar_*.jpg) and only
 * displayed in the UI — it is never added to the system prompt or any API request.
 */
@Composable
fun ProfileScreen(vm: AppViewModel, state: AppUiState) {
    val settings = state.settings
    val palette = LocalAtomindPalette.current
    var nickname by remember { mutableStateOf(settings.userNickname) }
    var persona by remember { mutableStateOf(settings.userPersona) }
    // Draft avatar state: applied only when Save is tapped.
    var pendingUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingCrop by remember { mutableStateOf<AvatarCrop?>(null) }
    var pendingClear by remember { mutableStateOf(false) }
    var showCrop by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingCrop = null
            pendingClear = false
            showCrop = true
        }
    }

    val dirty = nickname.trim().take(40) != settings.userNickname ||
        persona.trim() != settings.userPersona ||
        pendingUri != null || pendingClear

    fun applyAndClose() {
        val nextName = nickname.trim().take(40)
        val nextPersona = persona.trim()
        if (nextName != settings.userNickname) vm.setUserNickname(nextName)
        if (nextPersona != settings.userPersona) vm.setUserPersona(nextPersona)
        when {
            pendingUri != null -> vm.setUserAvatar(pendingUri!!, pendingCrop)
            pendingClear -> vm.clearUserAvatar()
        }
        vm.back()
    }

    // Discard drafts when leaving without saving (back gesture / top-bar back).
    BackHandler { vm.back() }

    AtomindPage(
        title = stringResource(R.string.settings_profile_title),
        onBack = { vm.back() },
        actions = {
            TextButton(onClick = { applyAndClose() }, enabled = dirty) {
                Text(
                    text = stringResource(R.string.action_save),
                    color = if (dirty) palette.accent else palette.textTertiary,
                    style = MaterialTheme.typography.labelLarge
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
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsSectionLabel(stringResource(R.string.settings_avatar))
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AtomindDimens.gutter, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pendingUri != null && !pendingClear) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = pendingUri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            UserAvatar(
                                path = if (pendingClear) "" else settings.userAvatarPath,
                                name = nickname,
                                size = 72.dp
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_avatar),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_avatar_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_avatar_change),
                                        color = palette.accent,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                if ((settings.userAvatarPath.isNotBlank() || pendingUri != null) && !pendingClear) {
                                    Spacer(Modifier.width(12.dp))
                                    TextButton(
                                        onClick = {
                                            pendingUri = null
                                            pendingCrop = null
                                            pendingClear = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_avatar_remove),
                                            color = palette.danger,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsSectionLabel(stringResource(R.string.settings_profile_section))
                SettingsCard {
                    Column(
                        modifier = Modifier.padding(horizontal = AtomindDimens.gutter, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_nickname),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_nickname_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        AtomindTextField(
                            value = nickname,
                            onValueChange = { next -> nickname = next.take(40) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.settings_nickname_placeholder)) }
                        )
                    }
                    SettingsDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = AtomindDimens.gutter, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_persona),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_persona_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        AtomindTextField(
                            value = persona,
                            onValueChange = { next -> persona = next },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = false,
                            minLines = 4,
                            maxLines = 10,
                            placeholder = { Text(stringResource(R.string.settings_persona_placeholder)) }
                        )
                    }
                }
            }
        }
    }

    val cropUri = pendingUri
    if (showCrop && cropUri != null) {
        AvatarCropDialog(
            uri = cropUri,
            onDismiss = {
                showCrop = false
                // Cancelling the crop discards the freshly picked image too.
                pendingUri = null
                pendingCrop = null
            },
            onApply = { crop ->
                pendingCrop = crop
                showCrop = false
            }
        )
    }
}
