package com.atomind.chat.ui.settings

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.atomind.chat.data.provider.ServicePreset
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette

/**
 * Unified LLM-style master-detail container with smooth forward/back transitions
 * shared by TTS, ASR, and Search provider settings.
 */
@Composable
internal fun ServiceProviderMasterDetail(
    selectedPreset: ServicePreset?,
    listContent: @Composable () -> Unit,
    detailContent: @Composable (ServicePreset) -> Unit
) {
    AnimatedContent(
        targetState = selectedPreset,
        transitionSpec = {
            if (targetState != null) {
                AtomindMotion.forwardNavTransform()
            } else {
                AtomindMotion.backNavTransform()
            }
        },
        label = "service-provider-master-detail"
    ) { editing ->
        if (editing == null) {
            listContent()
        } else {
            detailContent(editing)
        }
    }
}

/**
 * Standard second-level edit page mirroring ProviderEditScreen for TTS / ASR / Search presets.
 */
@Composable
internal fun ServicePresetEditPage(
    preset: ServicePreset,
    initialBaseUrl: String,
    initialApiKey: String,
    initialModel: String = "",
    initialVoice: String = "",
    showBaseUrl: Boolean = true,
    showApiKey: Boolean = true,
    showModel: Boolean = false,
    showVoice: Boolean = false,
    modelLabel: String = "模型 ID",
    voiceLabel: String = "音色 ID",
    apiKeyHint: String = "",
    onBack: () -> Unit,
    onSave: (baseUrl: String, apiKey: String, model: String, voice: String) -> Unit,
    testButtonLabel: String? = null,
    testing: Boolean = false,
    testResult: String? = null,
    testOk: Boolean? = null,
    onTest: ((baseUrl: String, apiKey: String, model: String, voice: String) -> Unit)? = null
) {
    val palette = LocalAtomindPalette.current
    var baseUrl by remember(preset.id) { mutableStateOf(initialBaseUrl.ifBlank { preset.baseUrl }) }
    var apiKey by remember(preset.id) { mutableStateOf(initialApiKey) }
    var model by remember(preset.id) { mutableStateOf(initialModel.ifBlank { preset.defaultModel }) }
    var voice by remember(preset.id) { mutableStateOf(initialVoice.ifBlank { preset.defaultVoice }) }
    var showKey by remember(preset.id) { mutableStateOf(false) }

    AtomindPage(
        title = preset.name,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsCard {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TagPill(preset.protocolTag)
                        if (!preset.needsKey) {
                            Text(
                                text = "免 Key / 自动复用",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent
                            )
                        }
                    }
                    if (preset.note.isNotBlank()) {
                        Text(
                            text = preset.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                    if (showBaseUrl) {
                        AtomindTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Base URL") },
                            singleLine = true,
                            placeholder = { Text(preset.baseUrl.ifBlank { "https://..." }) }
                        )
                    }
                    if (showApiKey) {
                        AtomindTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(if (preset.needsKey) "API Key" else "API Key（可选）") },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = null,
                                        tint = palette.textTertiary
                                    )
                                }
                            }
                        )
                        if (apiKeyHint.isNotBlank()) {
                            FieldHint(apiKeyHint)
                        }
                    }
                    if (showModel) {
                        AtomindTextField(
                            value = model,
                            onValueChange = { model = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(modelLabel) },
                            singleLine = true,
                            placeholder = { Text(preset.defaultModel) }
                        )
                    }
                    if (showVoice) {
                        AtomindTextField(
                            value = voice,
                            onValueChange = { voice = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(voiceLabel) },
                            singleLine = true,
                            placeholder = { Text(preset.defaultVoice) }
                        )
                    }
                }
            }

            if (testResult != null) {
                Text(
                    text = testResult,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (testOk == true) palette.accent else palette.danger,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (onTest != null && testButtonLabel != null) {
                    SecondaryButton(
                        text = testButtonLabel,
                        onClick = { onTest(baseUrl.trim(), apiKey.trim(), model.trim(), voice.trim()) },
                        enabled = !testing,
                        modifier = Modifier.weight(1f)
                    )
                }
                PrimaryButton(
                    text = "保存并启用",
                    onClick = { onSave(baseUrl.trim(), apiKey.trim(), model.trim(), voice.trim()) },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}