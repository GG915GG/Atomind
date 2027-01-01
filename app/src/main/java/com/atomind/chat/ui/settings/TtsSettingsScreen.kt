package com.atomind.chat.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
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
import com.atomind.chat.data.model.TtsVoicePreset
import com.atomind.chat.data.provider.ServicePreset
import com.atomind.chat.data.provider.ServicePresets
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.common.AtomindPill
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

private val qwenModels = listOf(
    "qwen-audio-3.1-tts-flash",
    "qwen-audio-3.1-tts-plus",
    "qwen-audio-3.0-tts-flash",
    "qwen-audio-3.0-tts-plus"
)
private val emotionKeys = listOf("manual", "happy", "sad", "angry", "gentle", "excited", "custom", "auto")

@Composable
fun TtsSettingsScreen(vm: AppViewModel, state: AppUiState) {
    val settings = state.settings
    var apiKey by remember { mutableStateOf(settings.qwenTtsApiKey) }
    var baseUrl by remember { mutableStateOf(settings.qwenTtsBaseUrl) }
    var localUrl by remember(settings.localTtsBaseUrl) { mutableStateOf(settings.localTtsBaseUrl) }
    var localModel by remember(settings.localTtsModel) { mutableStateOf(settings.localTtsModel) }
    var localVoice by remember(settings.localTtsVoice) { mutableStateOf(settings.localTtsVoice) }
    var instruction by remember { mutableStateOf(settings.qwenTtsInstruction) }
    var rateText by remember { mutableStateOf(settings.qwenTtsRate.toString()) }
    var pitchText by remember { mutableStateOf(settings.qwenTtsPitch.toString()) }
    var volumeText by remember { mutableStateOf(settings.qwenTtsVolume.toString()) }
    var voiceName by remember { mutableStateOf("") }
    var editingPreset by remember { mutableStateOf<ServicePreset?>(null) }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.enrollTtsVoice(uri, voiceName)
    }

    ServiceProviderMasterDetail(
        selectedPreset = editingPreset,
        detailContent = { preset ->
            val isCurrent = preset.route == settings.ttsRoute &&
                (preset.baseUrl.isBlank() ||
                    (preset.route == "local" && settings.localTtsBaseUrl.trimEnd('/').equals(preset.baseUrl.trimEnd('/'), ignoreCase = true)) ||
                    (preset.route == "qwen" && settings.qwenTtsBaseUrl.trimEnd('/').equals(preset.baseUrl.trimEnd('/'), ignoreCase = true)) ||
                    preset.route == "deepseek")
            ServicePresetEditPage(
                preset = preset,
                initialBaseUrl = when (preset.route) {
                    "qwen" -> if (isCurrent) settings.qwenTtsBaseUrl.ifBlank { preset.baseUrl } else preset.baseUrl
                    "local" -> if (isCurrent) settings.localTtsBaseUrl.ifBlank { preset.baseUrl } else preset.baseUrl
                    else -> preset.baseUrl
                },
                initialApiKey = when (preset.route) {
                    "qwen" -> if (isCurrent) settings.qwenTtsApiKey else ""
                    else -> ""
                },
                initialModel = if (isCurrent) {
                    if (preset.route == "local") settings.localTtsModel.ifBlank { preset.defaultModel } else settings.qwenTtsModel.ifBlank { preset.defaultModel }
                } else preset.defaultModel,
                initialVoice = when (preset.route) {
                    "local" -> if (isCurrent) settings.localTtsVoice.ifBlank { preset.defaultVoice } else preset.defaultVoice
                    "qwen" -> if (isCurrent) settings.qwenTtsVoice.ifBlank { preset.defaultVoice } else preset.defaultVoice
                    else -> settings.ttsVoice
                },
                showBaseUrl = preset.route != "deepseek",
                showApiKey = preset.route == "qwen",
                showModel = preset.route == "local",
                showVoice = preset.route == "local" || preset.route == "deepseek",
                apiKeyHint = if (preset.route == "qwen") stringResource(R.string.qwen_tts_key_hint) else "",
                onBack = { editingPreset = null },
                onSave = { newBase, newKey, newModel, newVoice ->
                    vm.setTtsRoute(preset.route)
                    when (preset.route) {
                        "qwen" -> {
                            baseUrl = newBase
                            vm.setQwenTtsBaseUrl(newBase)
                            if (newKey.isNotBlank()) {
                                apiKey = newKey
                                vm.setQwenTtsApiKey(newKey)
                            }
                        }
                        "local" -> {
                            localUrl = newBase
                            vm.setLocalTtsBaseUrl(newBase)
                            localModel = newModel
                            vm.setLocalTtsModel(newModel)
                            localVoice = newVoice
                            vm.setLocalTtsVoice(newVoice)
                        }
                        "deepseek" -> {
                            if (newVoice.isNotBlank()) vm.setTtsVoice(newVoice)
                        }
                    }
                    editingPreset = null
                }
            )
        },
        listContent = {
    AtomindPage(
        title = stringResource(R.string.tts_providers_title),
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
                title = "常用 TTS 供应商预设",
                presets = ServicePresets.tts,
                activeRoute = settings.ttsRoute,
                activeBaseUrl = when (settings.ttsRoute) {
                    "qwen" -> settings.qwenTtsBaseUrl
                    "local" -> settings.localTtsBaseUrl
                    else -> "https://api.deepseek.com"
                },
                onSelect = { preset ->
                    editingPreset = preset
                }
            )
            SettingsSectionLabel(stringResource(R.string.tts_route_section))
            ChoiceChips(
                options = listOf(
                    stringResource(R.string.tts_route_qwen),
                    stringResource(R.string.tts_route_local),
                    stringResource(R.string.tts_route_deepseek)
                ),
                selectedIndex = when (settings.ttsRoute) {
                    "qwen" -> 0
                    "local" -> 1
                    else -> 2
                },
                onSelect = { vm.setTtsRoute(listOf("qwen", "local", "deepseek")[it]) },
                columns = 3
            )

            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.tts_skip_parentheses),
                    subtitle = stringResource(R.string.tts_skip_parentheses_hint),
                    checked = settings.ttsSkipParentheses,
                    onCheckedChange = { vm.setTtsSkipParentheses(it) }
                )
            }

            AnimatedContent(
                targetState = settings.ttsRoute,
                transitionSpec = {
                    (fadeIn(tween(220, easing = AtomindMotion.EmphasizedDecelerate)) +
                        slideInVertically(tween(240, easing = AtomindMotion.EmphasizedDecelerate)) { it / 18 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 24 })
                },
                label = "tts-route-panel"
            ) { activeRoute ->
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (activeRoute) {
                "qwen" -> {
                    SettingsSectionLabel(stringResource(R.string.qwen_tts_title))
                    SettingsCard {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            AtomindTextField(
                                value = apiKey,
                                onValueChange = {
                                    apiKey = it
                                    vm.setQwenTtsApiKey(it.trim())
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.qwen_tts_api_key)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            FieldHint(stringResource(R.string.qwen_tts_key_hint))
                            Spacer(Modifier.height(8.dp))
                            AtomindTextField(
                                value = baseUrl,
                                onValueChange = {
                                    baseUrl = it
                                    vm.setQwenTtsBaseUrl(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.qwen_tts_base_url)) },
                                singleLine = true
                            )
                        }
                    }

                    SettingsSectionLabel(stringResource(R.string.qwen_tts_model))
                    ChoiceChips(
                        options = qwenModels,
                        selectedIndex = qwenModels.indexOf(settings.qwenTtsModel).coerceAtLeast(0),
                        onSelect = { vm.setQwenTtsModel(qwenModels[it]) },
                        columns = 2
                    )

                    SettingsSectionLabel(stringResource(R.string.qwen_tts_voice))
                    SettingsCard {
                        val available = settings.qwenTtsVoices.filter { it.model == settings.qwenTtsModel }
                        if (available.isEmpty()) {
                            SettingsRow(
                                title = stringResource(R.string.qwen_tts_no_voice),
                                subtitle = stringResource(R.string.qwen_tts_create_voice_hint),
                                onClick = null
                            )
                        }
                        available.forEach { preset ->
                            SettingsDivider()
                            VoiceRow(
                                name = preset.name,
                                voiceId = preset.voiceId,
                                selected = settings.qwenTtsVoice == preset.voiceId,
                                onSelect = { vm.setQwenTtsVoice(preset.voiceId) },
                                onDelete = { vm.deleteTtsVoice(preset) }
                            )
                        }
                        SettingsDivider()
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                stringResource(R.string.qwen_tts_create_voice),
                                style = MaterialTheme.typography.titleSmall,
                                color = LocalAtomindPalette.current.textPrimary
                            )
                            FieldHint(stringResource(R.string.qwen_tts_create_voice_hint))
                            Spacer(Modifier.height(6.dp))
                            AtomindTextField(
                                value = voiceName,
                                onValueChange = { voiceName = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.qwen_tts_voice_name)) },
                                singleLine = true,
                                placeholder = { Text("xiaoyinlang") }
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                SecondaryButton(
                                    text = state.ttsEnrollStatus?.let { stringResource(R.string.qwen_tts_voice_creating) + "…" }
                                        ?: stringResource(R.string.qwen_tts_choose_audio),
                                    onClick = {
                                        if (state.ttsEnrollStatus == null) {
                                            if (voiceName.isBlank()) voiceName = "voice-${System.currentTimeMillis() / 1000}"
                                            audioPicker.launch(arrayOf("audio/*"))
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    enabled = state.ttsEnrollStatus == null
                                )
                            }
                            state.ttsEnrollStatus?.let { status ->
                                Spacer(Modifier.height(4.dp))
                                FieldHint(status)
                            }
                        }
                    }

                    SettingsSectionLabel(stringResource(R.string.qwen_tts_emotion))
                    ChoiceChips(
                        options = listOf(
                            stringResource(R.string.emotion_manual),
                            stringResource(R.string.emotion_happy),
                            stringResource(R.string.emotion_sad),
                            stringResource(R.string.emotion_angry),
                            stringResource(R.string.emotion_gentle),
                            stringResource(R.string.emotion_excited),
                            stringResource(R.string.emotion_custom),
                            stringResource(R.string.emotion_auto)
                        ),
                        selectedIndex = emotionKeys.indexOf(settings.qwenTtsEmotion).coerceAtLeast(0),
                        onSelect = { vm.setQwenTtsEmotion(emotionKeys[it]) },
                        columns = 4
                    )
                    val autoEmotion = settings.qwenTtsEmotion == "auto"
                    SettingsCard {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            AtomindTextField(
                                value = if (autoEmotion) "" else instruction,
                                onValueChange = {
                                    instruction = it
                                    vm.setQwenTtsInstruction(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.qwen_tts_instruction)) },
                                singleLine = false,
                                minLines = 2,
                                maxLines = 4,
                                enabled = !autoEmotion,
                                placeholder = {
                                    Text(
                                        if (autoEmotion) stringResource(R.string.qwen_tts_auto_instruction)
                                        else stringResource(R.string.qwen_tts_instruction_hint)
                                    )
                                }
                            )
                            if (autoEmotion) {
                                FieldHint(stringResource(R.string.qwen_tts_auto_tool_hint))
                            }
                        }
                    }

                    SettingsSectionLabel(stringResource(R.string.qwen_tts_audio_params))
                    SettingsCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AtomindTextField(
                                value = rateText,
                                onValueChange = {
                                    rateText = it
                                    it.toFloatOrNull()?.let { v -> vm.setQwenTtsRate(v) }
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text("rate") },
                                singleLine = true,
                                keyboardType = KeyboardType.Decimal,
                                placeholder = { Text("0.5–2.0") }
                            )
                            AtomindTextField(
                                value = pitchText,
                                onValueChange = {
                                    pitchText = it
                                    it.toFloatOrNull()?.let { v -> vm.setQwenTtsPitch(v) }
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text("pitch") },
                                singleLine = true,
                                keyboardType = KeyboardType.Decimal,
                                placeholder = { Text("0.5–2.0") }
                            )
                            AtomindTextField(
                                value = volumeText,
                                onValueChange = {
                                    volumeText = it.filter { c -> c.isDigit() }
                                    volumeText.toIntOrNull()?.let { v -> vm.setQwenTtsVolume(v) }
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text("volume") },
                                singleLine = true,
                                keyboardType = KeyboardType.Number,
                                placeholder = { Text("0–100") }
                            )
                        }
                        SettingsDivider()
                        SwitchRow(
                            title = stringResource(R.string.qwen_tts_stream),
                            subtitle = stringResource(R.string.qwen_tts_stream_hint),
                            checked = settings.qwenTtsStream,
                            onCheckedChange = { vm.setQwenTtsStream(it) }
                        )
                    }
                }

                "local" -> {
                    SettingsSectionLabel(stringResource(R.string.tts_route_local))
                    SettingsCard {
                        Column(
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AtomindTextField(
                                value = localUrl,
                                onValueChange = {
                                    localUrl = it
                                    vm.setLocalTtsBaseUrl(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.settings_local_tts_url)) },
                                singleLine = true,
                                placeholder = { Text("https://api.siliconflow.cn/v1") }
                            )
                            AtomindTextField(
                                value = localModel,
                                onValueChange = {
                                    localModel = it
                                    vm.setLocalTtsModel(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("模型 ID") },
                                singleLine = true,
                                placeholder = { Text("FunAudioLLM/CosyVoice2-0.5B") }
                            )
                            AtomindTextField(
                                value = localVoice,
                                onValueChange = {
                                    localVoice = it
                                    vm.setLocalTtsVoice(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("音色 ID") },
                                singleLine = true,
                                placeholder = { Text("FunAudioLLM/CosyVoice2-0.5B:alex") }
                            )
                            FieldHint(stringResource(R.string.settings_local_tts_hint))
                        }
                    }
                }

                else -> {
                    SettingsSectionLabel(stringResource(R.string.tts_route_deepseek))
                    SettingsCard {
                        SettingsRow(
                            title = stringResource(R.string.settings_tts_voice),
                            subtitle = stringResource(R.string.settings_tts_voice_hint),
                            trailing = {
                                Row {
                                    AtomindPill(
                                        text = stringResource(R.string.tts_voice_stella),
                                        emphasized = settings.ttsVoice == "stella",
                                        onClick = { vm.setTtsVoice("stella") }
                                    )
                                    Spacer(Modifier.weight(0.1f))
                                    AtomindPill(
                                        text = stringResource(R.string.tts_voice_tide),
                                        emphasized = settings.ttsVoice == "tide",
                                        onClick = { vm.setTtsVoice("tide") }
                                    )
                                }
                            }
                        )
                        SettingsDivider()
                        Text(
                            text = stringResource(R.string.tts_deepseek_key_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAtomindPalette.current.textTertiary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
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
private fun VoiceRow(
    name: String,
    voiceId: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    SettingsRow(
        title = name,
        subtitle = voiceId,
        onClick = onSelect,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) {
                    Text(
                        stringResource(R.string.tts_voice_selected),
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalAtomindPalette.current.accent
                    )
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Close, contentDescription = null)
                    }
                }
            }
        }
    )
}
