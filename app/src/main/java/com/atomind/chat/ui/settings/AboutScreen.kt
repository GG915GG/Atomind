package com.atomind.chat.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.atomind.chat.BuildConfig
import com.atomind.chat.R
import com.atomind.chat.data.model.Protocol
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

/** App identity, supported protocols, and the privacy/data note. */
@Composable
fun AboutScreen(vm: AppViewModel, state: AppUiState) {
    val palette = LocalAtomindPalette.current
    var confirmingDeleteAll by remember { mutableStateOf(false) }
    var confirmingClearHistory by remember { mutableStateOf(false) }
    AtomindPage(
        title = stringResource(R.string.about_title),
        onBack = { vm.back() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 24.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.accent
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_version) + " " + BuildConfig.VERSION_NAME,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Created by 915GG, Built by Gemini and DeepSeek",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textTertiary
                )
            }

            SettingsCard {
                Text(
                    text = stringResource(R.string.about_body),
                    modifier = Modifier.padding(AtomindDimens.gutter),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }

            SettingsSectionLabel(stringResource(R.string.about_protocols))
            SettingsCard {
                val protocols = Protocol.entries
                protocols.forEachIndexed { index, protocol ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AtomindDimens.gutter, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = protocolDisplayName(protocol),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textPrimary
                        )
                        TagPill(text = protocol.name.replace('_', ' '))
                    }
                    if (index < protocols.lastIndex) SettingsDivider()
                }
            }

            SettingsCard {
                Column(
                    modifier = Modifier.padding(AtomindDimens.gutter),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.about_licenses),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.about_licenses_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            SettingsCard {
                Text(
                    text = stringResource(R.string.settings_data) + " · " + stringResource(R.string.settings_delete_all_body),
                    modifier = Modifier.padding(AtomindDimens.gutter),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
            }

            // Destructive data actions live here (moved out of Settings so that page stays purely
            // navigational), after the notes / protocols / licenses / data sections.
            SettingsCard {
                DangerRow(
                    text = stringResource(R.string.settings_clear_history),
                    onClick = { confirmingClearHistory = true }
                )
                SettingsDivider()
                DangerRow(
                    text = stringResource(R.string.settings_delete_all),
                    onClick = { confirmingDeleteAll = true }
                )
            }
        }
    }

    if (confirmingClearHistory) {
        ConfirmDialog(
            title = stringResource(R.string.settings_clear_history),
            body = stringResource(R.string.settings_clear_history_body),
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                confirmingClearHistory = false
                vm.clearAllConversations()
            },
            onDismiss = { confirmingClearHistory = false },
            destructive = true
        )
    }

    if (confirmingDeleteAll) {
        ConfirmDialog(
            title = stringResource(R.string.settings_delete_all),
            body = stringResource(R.string.settings_delete_all_body),
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                confirmingDeleteAll = false
                vm.deleteAllData()
            },
            onDismiss = { confirmingDeleteAll = false },
            destructive = true
        )
    }
}
