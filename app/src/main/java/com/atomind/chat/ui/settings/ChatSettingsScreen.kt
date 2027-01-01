package com.atomind.chat.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import com.atomind.chat.ui.common.UserAvatar
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel
import com.atomind.chat.vm.Screen

/**
 * Chat behaviour & personal profile settings (nickname, persona, switches). The default system
 * prompt now lives on the SystemPromptsScreen (default + presets), not here.
 */
@Composable
fun ChatSettingsScreen(vm: AppViewModel, state: AppUiState) {
    val settings = state.settings
    val palette = LocalAtomindPalette.current
    var searchCountText by remember(settings.searchCount) { mutableStateOf(settings.searchCount.toString()) }
    var compactRatioText by remember(settings.autoCompactRatio) {
        mutableStateOf((settings.autoCompactRatio * 100f).toInt().toString())
    }
    var compactMaxTokensText by remember(settings.autoCompactMaxTokens) {
        mutableStateOf(settings.autoCompactMaxTokens.toString())
    }
    var compactRetainText by remember(settings.autoCompactRetainRatio) {
        mutableStateOf((settings.autoCompactRetainRatio * 100f).toInt().toString())
    }
    var pickingModelFor by remember { mutableStateOf<String?>(null) } // "compact", "title", or "approval"
    val followLabel = stringResource(R.string.settings_model_follow_chat)
    fun modelSummary(providerId: String, modelId: String): String {
        if (providerId.isBlank() || modelId.isBlank()) return followLabel
        val pName = settings.providers.firstOrNull { it.id == providerId }?.name?.ifBlank { providerId } ?: providerId
        val mName = state.modelsByProvider[providerId]?.firstOrNull { it.id == modelId }?.displayName?.ifBlank { modelId } ?: modelId
        return "$pName · $mName"
    }

    AtomindPage(
        title = stringResource(R.string.settings_chat),
        onBack = { vm.back() }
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
                SettingsSectionLabel(stringResource(R.string.settings_profile_section))
                SettingsCard {
                    SettingsRow(
                        title = settings.userNickname.trim().ifEmpty { stringResource(R.string.settings_profile_title) },
                        subtitle = settings.userPersona
                            .takeIf { it.isNotBlank() }
                            ?.lineSequence()
                            ?.firstOrNull()
                            ?.take(80)
                            ?: stringResource(R.string.settings_profile_entry_subtitle),
                        leading = {
                            UserAvatar(
                                path = settings.userAvatarPath,
                                name = settings.userNickname,
                                size = 40.dp
                            )
                        },
                        onClick = { vm.navigate(Screen.Profile(fromChatSettings = true)) },
                        trailing = {
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )
                }
            }

            SettingsCard {
                SettingsRow(
                    title = stringResource(R.string.settings_search_count),
                    subtitle = stringResource(R.string.settings_search_count_hint),
                    trailing = {
                        AtomindTextField(
                            value = searchCountText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(2)
                                searchCountText = digits
                                vm.setSearchCount(digits.toIntOrNull() ?: 10)
                            },
                            modifier = Modifier.width(72.dp),
                            singleLine = true,
                            keyboardType = KeyboardType.Number
                        )
                    }
                )
            }

            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.settings_incognito),
                    subtitle = stringResource(R.string.settings_incognito_hint),
                    checked = settings.incognito,
                    onCheckedChange = { vm.toggleIncognito() }
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_send_time),
                    subtitle = stringResource(R.string.settings_send_time_hint),
                    checked = settings.sendCurrentTime,
                    onCheckedChange = { vm.setSendCurrentTime(it) }
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_auto_compact),
                    subtitle = stringResource(R.string.settings_auto_compact_hint),
                    checked = settings.autoCompact,
                    onCheckedChange = { vm.setAutoCompact(it) }
                )
                if (settings.autoCompact) {
                    SettingsDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        ChoiceChips(
                            options = listOf(
                                stringResource(R.string.settings_compact_mode_percent),
                                stringResource(R.string.settings_compact_mode_tokens)
                            ),
                            selectedIndex = if (settings.autoCompactMode == "tokens") 1 else 0,
                            onSelect = { idx -> vm.setAutoCompactMode(if (idx == 1) "tokens" else "percent") },
                            columns = 2
                        )
                    }
                    SettingsDivider()
                    if (settings.autoCompactMode == "tokens") {
                        SettingsRow(
                            title = stringResource(R.string.settings_compact_max_tokens),
                            subtitle = stringResource(R.string.settings_compact_max_tokens_hint),
                            trailing = {
                                AtomindTextField(
                                    value = compactMaxTokensText,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(7)
                                        compactMaxTokensText = digits
                                        digits.toIntOrNull()?.let { tokens -> vm.setAutoCompactMaxTokens(tokens) }
                                    },
                                    modifier = Modifier.width(96.dp),
                                    singleLine = true,
                                    keyboardType = KeyboardType.Number
                                )
                            }
                        )
                    } else {
                        SettingsRow(
                            title = stringResource(R.string.settings_compact_ratio),
                            subtitle = stringResource(R.string.settings_compact_ratio_hint),
                            trailing = {
                                AtomindTextField(
                                    value = compactRatioText,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(2)
                                        compactRatioText = digits
                                        digits.toIntOrNull()?.let { pct -> vm.setAutoCompactRatio(pct / 100f) }
                                    },
                                    modifier = Modifier.width(72.dp),
                                    singleLine = true,
                                    keyboardType = KeyboardType.Number
                                )
                            }
                        )
                    }
                    SettingsDivider()
                    SettingsRow(
                        title = stringResource(R.string.settings_compact_retain),
                        subtitle = stringResource(R.string.settings_compact_retain_hint),
                        trailing = {
                            AtomindTextField(
                                value = compactRetainText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(2)
                                    compactRetainText = digits
                                    digits.toIntOrNull()?.let { pct -> vm.setAutoCompactRetainRatio(pct / 100f) }
                                },
                                modifier = Modifier.width(72.dp),
                                singleLine = true,
                                keyboardType = KeyboardType.Number
                            )
                        }
                    )
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.settings_compact_model),
                        subtitle = modelSummary(settings.compactProviderId, settings.compactModelId),
                        onClick = { pickingModelFor = "compact" }
                    )
                }
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_title_model),
                    subtitle = modelSummary(settings.titleProviderId, settings.titleModelId),
                    onClick = { pickingModelFor = "title" }
                )
                SettingsDivider()
                NavRow(
                    title = "Shell 审批模型（辅助模型）",
                    subtitle = modelSummary(settings.approvalProviderId, settings.approvalModelId),
                    onClick = { pickingModelFor = "approval" }
                )
                SettingsDivider()
                SwitchRow(
                    title = "界面显示压缩按钮",
                    subtitle = "在聊天顶栏显示快捷压缩按钮；关闭后仍可使用 /compact 指令压缩长对话。",
                    checked = settings.showCompactButton,
                    onCheckedChange = { vm.setShowCompactButton(it) }
                )
                SettingsDivider()
                SwitchRow(
                    title = "提示已触发世界书条数",
                    subtitle = "在酒馆角色对话命中世界书关键词时弹出「已触发世界书 N 条」提示。",
                    checked = settings.rpWorldbookToastEnabled,
                    onCheckedChange = { vm.setRpWorldbookToastEnabled(it) }
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_read_aloud),
                    subtitle = stringResource(R.string.settings_read_aloud_hint),
                    checked = settings.readAloud,
                    onCheckedChange = { vm.setReadAloud(it) }
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_show_tokens),
                    checked = settings.showTokenUsage,
                    onCheckedChange = { vm.toggleShowTokenUsage() }
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_show_reasoning),
                    checked = settings.showReasoning,
                    onCheckedChange = { vm.toggleShowReasoning() }
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_send_on_enter),
                    checked = settings.sendOnEnter,
                    onCheckedChange = { vm.toggleSendOnEnter() }
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_haptics),
                    checked = settings.hapticFeedback,
                    onCheckedChange = { vm.toggleHaptics() }
                )
            }
        }
    }

    pickingModelFor?.let { target ->
        val allModels = remember(settings.providers, state.modelsByProvider) {
            settings.providers.flatMap { p ->
                val list = state.modelsByProvider[p.id].orEmpty()
                list.map { m -> Triple(p.id, p.name.ifBlank { p.id }, m) }
            }
        }
        AlertDialog(
            onDismissRequest = { pickingModelFor = null },
            containerColor = palette.sheetBackground,
            titleContentColor = palette.textPrimary,
            title = {
                Text(
                    when (target) {
                        "compact" -> stringResource(R.string.settings_compact_model)
                        "approval" -> "Shell 审批模型（辅助模型）"
                        else -> stringResource(R.string.settings_title_model)
                    }
                )
            },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    item {
                        Text(
                            text = followLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.accent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (target) {
                                        "compact" -> vm.setCompactModel("", "")
                                        "approval" -> vm.setApprovalModel("", "")
                                        else -> vm.setTitleModel("", "")
                                    }
                                    pickingModelFor = null
                                }
                                .padding(vertical = 12.dp)
                        )
                    }
                    items(allModels, key = { it.first + "/" + it.third.id }) { (pid, pname, model) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (target) {
                                        "compact" -> vm.setCompactModel(pid, model.id)
                                        "approval" -> vm.setApprovalModel(pid, model.id)
                                        else -> vm.setTitleModel(pid, model.id)
                                    }
                                    pickingModelFor = null
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(model.displayName.ifBlank { model.id }, color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                            Text(pname, color = palette.textTertiary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickingModelFor = null }) {
                    Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                }
            }
        )
    }
}
