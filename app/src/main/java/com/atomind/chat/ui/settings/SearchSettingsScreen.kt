package com.atomind.chat.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.data.provider.ServicePreset
import com.atomind.chat.data.provider.ServicePresets
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

private const val DEEPSEEK_API_KEYS_URL = "https://platform.deepseek.com/api_keys"

/**
 * Web search settings page under Providers → Web search.
 *
 * Two routes:
 * - "bing_free": built-in key-free Bing results page (default), works immediately.
 * - "deepseek": official DeepSeek Search API; empty key/base URL falls back to the configured
 *   DeepSeek LLM provider so existing installs keep working.
 *
 * The guide card at the top gives beginners a one-tap way to open DeepSeek's API-key page and
 * reminds them that free Bing needs no key at all.
 */
@Composable
fun SearchSettingsScreen(vm: AppViewModel, state: AppUiState) {
    val settings = state.settings
    val palette = LocalAtomindPalette.current
    val uriHandler = LocalUriHandler.current
    val route = settings.searchRoute.ifBlank { "bing_free" }

    var apiKey by remember(settings.searchApiKey) { mutableStateOf(settings.searchApiKey) }
    var baseUrl by remember(settings.searchBaseUrl) { mutableStateOf(settings.searchBaseUrl) }
    var countText by remember(settings.searchCount) { mutableStateOf(settings.searchCount.toString()) }
    var editingPreset by remember { mutableStateOf<ServicePreset?>(null) }

    ServiceProviderMasterDetail(
        selectedPreset = editingPreset,
        detailContent = { preset ->
            val isCurrent = preset.route == route
            ServicePresetEditPage(
                preset = preset,
                initialBaseUrl = if (isCurrent) settings.searchBaseUrl.ifBlank { preset.baseUrl } else preset.baseUrl,
                initialApiKey = if (isCurrent) settings.searchApiKey else "",
                showBaseUrl = preset.route != "bing_free",
                showApiKey = preset.route != "bing_free",
                apiKeyHint = if (preset.route == "deepseek") "留空可自动复用 DeepSeek LLM 密钥" else "",
                onBack = { editingPreset = null },
                onSave = { newBase, newKey, _, _ ->
                    vm.setSearchRoute(preset.route)
                    baseUrl = newBase
                    vm.setSearchBaseUrl(newBase)
                    apiKey = newKey
                    vm.setSearchApiKey(newKey)
                    editingPreset = null
                },
                testButtonLabel = if (state.searchTesting) stringResource(R.string.search_test_testing) else stringResource(R.string.search_test_button),
                testing = state.searchTesting,
                testResult = state.searchTestResult,
                testOk = state.searchTestOk,
                onTest = { newBase, newKey, _, _ ->
                    vm.setSearchRoute(preset.route)
                    vm.setSearchBaseUrl(newBase)
                    vm.setSearchApiKey(newKey)
                    vm.testSearch()
                }
            )
        },
        listContent = {
    AtomindPage(
        title = stringResource(R.string.search_providers_title),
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
                title = "常用联网搜索预设",
                presets = ServicePresets.search,
                activeRoute = route,
                activeBaseUrl = settings.searchBaseUrl,
                onSelect = { preset ->
                    editingPreset = preset
                }
            )
            SettingsSectionLabel(stringResource(R.string.search_guide_section))
            SettingsCard {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        text = stringResource(R.string.search_guide_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.search_guide_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            runCatching { uriHandler.openUri(DEEPSEEK_API_KEYS_URL) }
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.search_guide_open_deepseek),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent
                        )
                    }
                    FieldHint(stringResource(R.string.search_guide_free_hint))
                }
            }

            SettingsSectionLabel(stringResource(R.string.search_route_section))
            SettingsCard {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    val activePreset = ServicePresets.search.firstOrNull { it.route == route }
                    Text(
                        text = "当前激活：${activePreset?.name ?: route}",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    FieldHint(
                        when (route) {
                            "deepseek" -> stringResource(R.string.search_route_deepseek_hint)
                            "bing_free" -> stringResource(R.string.search_route_bing_hint)
                            else -> activePreset?.note?.ifBlank { "点击上方对应预设卡片即可编辑并保存配置。" } ?: "点击上方对应预设卡片即可编辑并保存配置。"
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = route == "deepseek",
                enter = expandVertically(tween(240, easing = AtomindMotion.EmphasizedDecelerate)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SettingsSectionLabel(stringResource(R.string.search_deepseek_section))
                SettingsCard {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        AtomindTextField(
                            value = apiKey,
                            onValueChange = {
                                apiKey = it
                                vm.setSearchApiKey(it)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.search_api_key)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        FieldHint(stringResource(R.string.search_api_key_hint))
                        Spacer(Modifier.height(8.dp))
                        AtomindTextField(
                            value = baseUrl,
                            onValueChange = {
                                baseUrl = it
                                vm.setSearchBaseUrl(it)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.search_base_url)) },
                            singleLine = true,
                            placeholder = { Text("https://api.deepseek.com") }
                        )
                        FieldHint(stringResource(R.string.search_base_url_hint))
                    }
                }
                }
            }

            SettingsSectionLabel(stringResource(R.string.search_count_section))
            SettingsCard {
                SettingsRow(
                    title = stringResource(R.string.search_count_label),
                    trailing = {
                        AtomindTextField(
                            value = countText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(2)
                                countText = digits
                                vm.setSearchCount(digits.toIntOrNull() ?: 10)
                            },
                            modifier = Modifier.width(72.dp),
                            singleLine = true,
                            keyboardType = KeyboardType.Number
                        )
                    }
                )
            }

            SettingsSectionLabel(stringResource(R.string.search_test_section))
            SettingsCard {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    SecondaryButton(
                        text = if (state.searchTesting) {
                            stringResource(R.string.search_test_testing)
                        } else {
                            stringResource(R.string.search_test_button)
                        },
                        onClick = { vm.testSearch() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.searchTesting
                    )
                    state.searchTestResult?.let { result ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = result,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.searchTestOk == true) palette.success else palette.danger
                        )
                    }
                }
            }
        }
    }
        }
    )
}
