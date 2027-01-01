package com.atomind.chat.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

/** Secondary page behind Settings → 语言 / Language. Picking a row applies it and pops back. */
@Composable
fun LanguageScreen(vm: AppViewModel, state: AppUiState) {
    val palette = LocalAtomindPalette.current
    val options = listOf(
        "" to stringResource(R.string.language_system),
        "zh-CN" to stringResource(R.string.language_zh),
        "en" to stringResource(R.string.language_en),
        "ja" to stringResource(R.string.language_ja)
    )

    AtomindPage(
        title = stringResource(R.string.settings_language),
        onBack = { vm.back() }
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 12.dp, bottom = 32.dp)
        ) {
            SettingsCard {
                options.forEachIndexed { index, (tag, label) ->
                    val selected = state.settings.language == tag
                    if (index > 0) SettingsDivider()
                    SettingsRow(
                        title = label,
                        onClick = {
                            vm.setLanguage(tag)
                            vm.back()
                        },
                        trailing = {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Text("")
                            }
                        }
                    )
                }
            }
        }
    }
}
