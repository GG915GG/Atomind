package com.atomind.chat.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.data.media.AsrClient
import com.atomind.chat.data.provider.ServicePreset
import com.atomind.chat.data.provider.ServicePresets
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

/**
 * ASR (speech-to-text) settings page under Providers → ASR voice input.
 *
 * Three routes share one page: DeepSeek's standalone /v1/tools/asr, the OpenAI-compatible
 * /audio/transcriptions endpoint, and a custom OpenAI-compatible server. A status card at the top
 * tells the user whether voice input is usable and where its key comes from, because an empty
 * DeepSeek route silently falls back to the configured DeepSeek LLM provider.
 */
@Composable
fun AsrSettingsScreen(vm: AppViewModel, state: AppUiState) {
    val settings = state.settings
    val palette = LocalAtomindPalette.current
    val route = AsrClient.normalizeRoute(settings.asrRoute)

    var apiKey by remember(settings.asrApiKey) { mutableStateOf(settings.asrApiKey) }
    var baseUrl by remember(settings.asrBaseUrl) { mutableStateOf(settings.asrBaseUrl) }
    var model by remember(settings.asrModel) { mutableStateOf(settings.asrModel) }
    var editingPreset by remember { mutableStateOf<ServicePreset?>(null) }

    val status = AsrClient.status(settings)

    ServiceProviderMasterDetail(
        selectedPreset = editingPreset,
        detailContent = { preset ->
            val isCurrent = preset.route == route &&
                (preset.baseUrl.isBlank() || settings.asrBaseUrl.isBlank() ||
                    settings.asrBaseUrl.trimEnd('/').equals(preset.baseUrl.trimEnd('/'), ignoreCase = true))
            ServicePresetEditPage(
                preset = preset,
                initialBaseUrl = if (isCurrent) settings.asrBaseUrl.ifBlank { preset.baseUrl } else preset.baseUrl,
                initialApiKey = if (isCurrent) settings.asrApiKey else "",
                initialModel = if (isCurrent) settings.asrModel.ifBlank { preset.defaultModel } else preset.defaultModel,
                showBaseUrl = true,
                showApiKey = true,
                showModel = preset.route != AsrClient.ROUTE_DEEPSEEK,
                apiKeyHint = if (preset.route == AsrClient.ROUTE_DEEPSEEK) "留空可自动复用 DeepSeek LLM 密钥" else "",
                onBack = { editingPreset = null },
                onSave = { newBase, newKey, newModel, _ ->
                    vm.setAsrRoute(preset.route)
                    baseUrl = newBase
                    vm.setAsrBaseUrl(newBase)
                    apiKey = newKey
                    vm.setAsrApiKey(newKey)
                    if (newModel.isNotBlank()) {
                        model = newModel
                        vm.setAsrModel(newModel)
                    }
                    editingPreset = null
                }
            )
        },
        listContent = {
    AtomindPage(
        title = stringResource(R.string.asr_providers_title),
        onBack = { vm.back() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ServicePresetSection(
                title = "常用 ASR 语音识别预设",
                presets = ServicePresets.asr,
                activeRoute = route,
                activeBaseUrl = settings.asrBaseUrl,
                onSelect = { preset ->
                    editingPreset = preset
                }
            )
            SettingsSectionLabel(stringResource(R.string.asr_status_section))
            SettingsCard {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        text = when (status) {
                            AsrClient.Status.OWN_KEY -> stringResource(R.string.asr_status_own_key)
                            AsrClient.Status.REUSED_DEEPSEEK -> stringResource(R.string.asr_status_reused_deepseek)
                            AsrClient.Status.CONFIGURED_NO_KEY -> stringResource(R.string.asr_status_configured_no_key)
                            AsrClient.Status.UNCONFIGURED -> stringResource(R.string.asr_status_unconfigured)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = when (status) {
                            AsrClient.Status.UNCONFIGURED -> palette.danger
                            else -> palette.accent
                        }
                    )
                    if (status == AsrClient.Status.UNCONFIGURED) {
                        FieldHint(stringResource(R.string.asr_status_unconfigured_hint))
                    }
                }
            }

            SettingsSectionLabel(stringResource(R.string.asr_route_section))
            ChoiceChips(
                options = listOf(
                    stringResource(R.string.asr_route_deepseek),
                    stringResource(R.string.asr_route_openai),
                    stringResource(R.string.asr_route_custom)
                ),
                selectedIndex = when (route) {
                    AsrClient.ROUTE_OPENAI -> 1
                    AsrClient.ROUTE_CUSTOM -> 2
                    else -> 0
                },
                onSelect = {
                    vm.setAsrRoute(
                        listOf(
                            AsrClient.ROUTE_DEEPSEEK,
                            AsrClient.ROUTE_OPENAI,
                            AsrClient.ROUTE_CUSTOM
                        )[it]
                    )
                },
                columns = 3
            )

            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    (fadeIn(tween(220, easing = AtomindMotion.EmphasizedDecelerate)) +
                        slideInVertically(tween(240, easing = AtomindMotion.EmphasizedDecelerate)) { it / 18 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 24 })
                },
                label = "asr-route-panel"
            ) { activeRoute ->
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (activeRoute) {
                AsrClient.ROUTE_OPENAI -> {
                    SettingsSectionLabel(stringResource(R.string.asr_openai_section))
                    SettingsCard {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            AtomindTextField(
                                value = apiKey,
                                onValueChange = {
                                    apiKey = it
                                    vm.setAsrApiKey(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.asr_api_key)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            FieldHint(stringResource(R.string.asr_openai_key_hint))
                            Spacer(Modifier.height(8.dp))
                            AtomindTextField(
                                value = baseUrl,
                                onValueChange = {
                                    baseUrl = it
                                    vm.setAsrBaseUrl(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.asr_openai_base_url)) },
                                singleLine = true,
                                placeholder = { Text(AsrClient.DEFAULT_OPENAI_BASE) }
                            )
                            FieldHint(stringResource(R.string.asr_openai_base_url_hint))
                        }
                    }
                    ModelField(model) { model = it; vm.setAsrModel(it) }
                }

                AsrClient.ROUTE_CUSTOM -> {
                    SettingsSectionLabel(stringResource(R.string.asr_custom_section))
                    SettingsCard {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            AtomindTextField(
                                value = baseUrl,
                                onValueChange = {
                                    baseUrl = it
                                    vm.setAsrBaseUrl(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.asr_custom_base_url)) },
                                singleLine = true,
                                placeholder = { Text("http://192.168.1.10:8000/v1") }
                            )
                            FieldHint(stringResource(R.string.asr_custom_base_url_hint))
                            Spacer(Modifier.height(8.dp))
                            AtomindTextField(
                                value = apiKey,
                                onValueChange = {
                                    apiKey = it
                                    vm.setAsrApiKey(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.asr_api_key)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            FieldHint(stringResource(R.string.asr_custom_key_hint))
                        }
                    }
                    ModelField(model) { model = it; vm.setAsrModel(it) }
                }

                else -> {
                    SettingsSectionLabel(stringResource(R.string.asr_deepseek_section))
                    SettingsCard {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            AtomindTextField(
                                value = apiKey,
                                onValueChange = {
                                    apiKey = it
                                    vm.setAsrApiKey(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.asr_api_key)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            FieldHint(stringResource(R.string.asr_api_key_hint))
                            Spacer(Modifier.height(8.dp))
                            AtomindTextField(
                                value = baseUrl,
                                onValueChange = {
                                    baseUrl = it
                                    vm.setAsrBaseUrl(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.asr_deepseek_base_url)) },
                                singleLine = true,
                                placeholder = { Text(AsrClient.DEFAULT_DEEPSEEK_BASE) }
                            )
                            FieldHint(stringResource(R.string.asr_deepseek_base_url_hint))
                        }
                    }
                }
            }
                }
            }
        }
    }
        }
    )
}

@Composable
private fun ModelField(model: String, onValueChange: (String) -> Unit) {
    SettingsSectionLabel(stringResource(R.string.asr_model_label))
    SettingsCard {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            AtomindTextField(
                value = model,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.asr_model_label)) },
                singleLine = true,
                placeholder = { Text(AsrClient.DEFAULT_MODEL) }
            )
            FieldHint(stringResource(R.string.asr_model_hint))
        }
    }
}
