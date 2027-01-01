package com.atomind.chat.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel
import com.atomind.chat.vm.Screen

/**
 * Modular plugin manager: lets the user mount / unmount / uninstall heavy optional features
 * (Linux Sandbox, RP Tavern, Agent Skills, Long-Term Memory, Translate) so the core client
 * stays minimal when desired.
 */
@Composable
fun ModulesScreen(vm: AppViewModel, state: AppUiState) {
    val settings = state.settings
    val palette = LocalAtomindPalette.current
    var confirmUninstallRp by remember { mutableStateOf(false) }
    var confirmDeleteSandbox by remember { mutableStateOf(false) }

    AtomindPage(
        title = "插件与模块化",
        onBack = { vm.back() }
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
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "核心主体保持轻量，所有重功能按模块装载/卸载",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "仿照 DSH 插件管理器设计：停用不会删除已有数据；模块或工具状态变更仅在最新消息末尾追加 <system-reminder>，保持历史 KV-Cache 前缀稳定。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            SettingsSectionLabel("核心扩展插件")
            // ---- Linux Sandbox ----
            ModulePluginCard(
                title = "Linux 沙盒",
                description = if (settings.sandboxDeleted) "rootfs 已删除，可从配置中重新恢复" else sandboxEntrySubtitle(state),
                statusLabel = when {
                    settings.sandboxDeleted -> "已卸载"
                    settings.sandboxEnabled -> "已装载"
                    else -> "已停用"
                },
                statusActive = settings.sandboxEnabled && !settings.sandboxDeleted,
                checked = settings.sandboxEnabled && !settings.sandboxDeleted,
                onCheckedChange = { vm.setSandboxEnabled(it) },
                actions = {
                    SecondaryButton(
                        text = "管理 / 权限",
                        onClick = { vm.navigate(Screen.Sandbox) },
                        modifier = Modifier.weight(1f)
                    )
                    if (!settings.sandboxDeleted) {
                        SecondaryButton(
                            text = "卸载 rootfs",
                            onClick = { confirmDeleteSandbox = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            )

            // ---- RP Tavern ----
            ModulePluginCard(
                title = "酒馆（SillyTavern 角色扮演）",
                description = if (settings.rpUninstalled) {
                    "重新开启即可重新装载角色扮演模块"
                } else {
                    "${state.rpCards.size} 张角色卡 · ${state.rpWorldBooks.size} 本世界书"
                },
                statusLabel = when {
                    settings.rpUninstalled -> "已卸载"
                    settings.rpEnabled -> "已装载"
                    else -> "已停用"
                },
                statusActive = settings.rpEnabled && !settings.rpUninstalled,
                checked = settings.rpEnabled && !settings.rpUninstalled,
                onCheckedChange = { enabled -> vm.setRpEnabled(enabled) },
                actions = if (settings.rpEnabled && !settings.rpUninstalled) {
                    {
                        SecondaryButton(
                            text = "进入酒馆",
                            onClick = { vm.navigate(Screen.RpLibrary) },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "卸载并清空",
                            onClick = { confirmUninstallRp = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else null
            )

            // ---- Agent Skills ----
            ModulePluginCard(
                title = "Agent 技能（SKILL.md）",
                description = "按需加载技能说明 · ${state.skills.count { it.enabled }} / ${state.skills.size} 已启用",
                statusLabel = if (settings.moduleSkillsEnabled) "已装载" else "已停用",
                statusActive = settings.moduleSkillsEnabled,
                checked = settings.moduleSkillsEnabled,
                onCheckedChange = { vm.setModuleSkillsEnabled(it) },
                actions = if (settings.moduleSkillsEnabled) {
                    {
                        SecondaryButton(
                            text = "管理技能",
                            onClick = { vm.navigate(Screen.Skills) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else null
            )

            // ---- Long-term Memory ----
            ModulePluginCard(
                title = "长期记忆",
                description = "跨会话保留用户偏好与事实 · 已保存 ${state.memories.size} 条",
                statusLabel = if (settings.moduleMemoryEnabled && settings.agentMemoryEnabled) "已装载" else "已停用",
                statusActive = settings.moduleMemoryEnabled && settings.agentMemoryEnabled,
                checked = settings.moduleMemoryEnabled && settings.agentMemoryEnabled,
                onCheckedChange = { vm.setModuleMemoryEnabled(it) },
                actions = if (settings.moduleMemoryEnabled) {
                    {
                        SecondaryButton(
                            text = "管理记忆",
                            onClick = { vm.navigate(Screen.Memory) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else null
            )

            // ---- Translate ----
            ModulePluginCard(
                title = "全屏翻译与划译",
                description = "控制侧边栏全屏翻译入口是否显示",
                statusLabel = if (settings.moduleTranslateEnabled) "已装载" else "已停用",
                statusActive = settings.moduleTranslateEnabled,
                checked = settings.moduleTranslateEnabled,
                onCheckedChange = { vm.setModuleTranslateEnabled(it) }
            )
        }
    }

    if (confirmUninstallRp) {
        ConfirmDialog(
            title = "卸载酒馆模块？",
            body = "将隐藏酒馆入口并清空本地保存的角色卡与世界书数据。后续随时可以重新开启装载。",
            confirmText = "卸载",
            onConfirm = {
                confirmUninstallRp = false
                vm.uninstallRpModule()
            },
            onDismiss = { confirmUninstallRp = false },
            destructive = true
        )
    }

    if (confirmDeleteSandbox) {
        ConfirmDialog(
            title = "卸载 Linux 沙盒？",
            body = "将删除已安装的 rootfs（释放约 54 MB），后续可随时从 GitHub Release 或内置包恢复。",
            confirmText = "卸载",
            onConfirm = {
                confirmDeleteSandbox = false
                vm.deleteSandboxRootfs(false)
            },
            onDismiss = { confirmDeleteSandbox = false },
            destructive = true
        )
    }
}

@Composable
private fun ModulePluginCard(
    title: String,
    description: String,
    statusLabel: String,
    statusActive: Boolean,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    actions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null
) {
    val palette = LocalAtomindPalette.current
    SettingsCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (statusActive) palette.accent else palette.textTertiary,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (statusActive) palette.accent.copy(alpha = 0.14f) else palette.surfaceSunken
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        SwitchRow(
            title = title,
            subtitle = description,
            checked = checked,
            onCheckedChange = onCheckedChange
        )
        if (actions != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = actions
            )
        }
    }
}
