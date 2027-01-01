package com.atomind.chat.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel
import com.atomind.chat.vm.Screen

/**
 * API providers hub: LLM, TTS, ASR and web search are four separate third-level pages.
 * Tapping a row opens the matching configuration page.
 */
@Composable
fun ProvidersScreen(vm: AppViewModel, state: AppUiState) {
    AtomindPage(
        title = stringResource(R.string.providers_title),
        onBack = { vm.back() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 16.dp, bottom = 32.dp)
        ) {
            SettingsCard {
                SettingsRow(
                    title = stringResource(R.string.providers_llm_tab),
                    subtitle = stringResource(R.string.providers_llm_tab_hint),
                    onClick = { vm.navigate(Screen.LlmProviders) }
                )
                SettingsDivider()
                SettingsRow(
                    title = stringResource(R.string.providers_tts_tab),
                    subtitle = stringResource(R.string.providers_tts_tab_hint),
                    onClick = { vm.navigate(Screen.TtsProviders) }
                )
                SettingsDivider()
                SettingsRow(
                    title = stringResource(R.string.providers_asr_tab),
                    subtitle = stringResource(R.string.providers_asr_tab_hint),
                    onClick = { vm.navigate(Screen.AsrProviders) }
                )
                SettingsDivider()
                SettingsRow(
                    title = stringResource(R.string.providers_search_tab),
                    subtitle = stringResource(R.string.providers_search_tab_hint),
                    onClick = { vm.navigate(Screen.SearchProviders) }
                )
            }
        }
    }
}
