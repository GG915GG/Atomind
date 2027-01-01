package com.atomind.chat.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.atomind.chat.BuildConfig
import com.atomind.chat.R
import com.atomind.chat.ui.common.UserAvatar
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.ThemeMode
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel
import com.atomind.chat.vm.Screen

/**
 * Settings home. Only navigation entries live here: every group of controls has its own page, so
 * this list stays readable and nothing is edited inline. Destructive data actions now live on the
 * About page, keeping this list purely navigational.
 */
@Composable
fun SettingsScreen(vm: AppViewModel, state: AppUiState) {
    val settings = state.settings
    val palette = LocalAtomindPalette.current
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        android.util.Log.d("AtomindImport", "settings picker result uri=$uri")
        if (uri != null) vm.importConversations(uri)
    }
    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) vm.exportFullBackup(uri)
    }
    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importFullBackup(uri)
    }

    val designStyle = DesignStyle.fromKey(settings.designStyle)
    val themeMode = ThemeMode.fromKey(settings.themeMode)
    var searchQuery by remember { mutableStateOf("") }

    data class SearchItem(
        val title: String,
        val subtitle: String,
        val keywords: String,
        val onClick: () -> Unit
    )

    val allSearchItems = listOf(
        SearchItem(settings.userNickname.trim().ifEmpty { stringResource(R.string.settings_profile_title) }, stringResource(R.string.settings_profile_entry_subtitle), "profile avatar nickname 个人 头像 昵称") { vm.navigate(Screen.Profile(fromSettings = true)) },
        SearchItem(stringResource(R.string.settings_language), stringResource(languageLabelRes(settings.language)), "language locale 中文 英文 日文 语言") { vm.navigate(Screen.Language) },
        SearchItem(stringResource(R.string.settings_appearance), stringResource(designStyleLabelRes(designStyle)), "theme dark light style aurora warm 主题 外观 深色 浅色 极光 暖纸") { vm.navigate(Screen.Appearance) },
        SearchItem(stringResource(R.string.settings_auto_compact), stringResource(R.string.settings_auto_compact_hint), "compact context token 压缩 上下文") { vm.navigate(Screen.ChatSettings) },
        SearchItem(stringResource(R.string.settings_chat), stringResource(R.string.settings_chat_subtitle), "chat reasoning time math markdown 对话 聊天 思考 公式") { vm.navigate(Screen.ChatSettings) },
        SearchItem("插件与模块化", "管理沙盒、酒馆、技能、记忆、翻译等模块", "plugin module addon 插件 模块 卸载 装载") { vm.navigate(Screen.Modules) },
        SearchItem(stringResource(R.string.settings_providers), stringResource(R.string.providers_count_fmt, settings.providers.size), "api provider key llm model 供应商 密钥 接口 模型") { vm.navigate(Screen.Providers) },
        SearchItem(stringResource(R.string.providers_llm_tab), stringResource(R.string.providers_llm_tab_hint), "llm openai deepseek anthropic gemini 大模型") { vm.navigate(Screen.LlmProviders) },
        SearchItem(stringResource(R.string.providers_tts_tab), stringResource(R.string.providers_tts_tab_hint), "tts voice speech audio qwen 语音 合成 朗读") { vm.navigate(Screen.TtsProviders) },
        SearchItem(stringResource(R.string.providers_asr_tab), stringResource(R.string.providers_asr_tab_hint), "asr stt whisper voice input 语音 识别 转写") { vm.navigate(Screen.AsrProviders) },
        SearchItem(stringResource(R.string.providers_search_tab), stringResource(R.string.providers_search_tab_hint), "search web bing tavily bocha 搜索 联网") { vm.navigate(Screen.SearchProviders) },
        SearchItem(stringResource(R.string.prompts_page_title), stringResource(R.string.prompts_entry_subtitle, settings.systemPromptPresets.size), "prompt system persona 提示词 人设") { vm.navigate(Screen.SystemPrompts) },
        SearchItem(stringResource(R.string.settings_import), stringResource(R.string.settings_import_hint), "import history chatgpt deepseek 导入") { importLauncher.launch(arrayOf("application/json", "text/plain", "text/markdown", "*/*")) },
        SearchItem(stringResource(R.string.settings_backup_export), stringResource(R.string.settings_backup_export_hint), "backup export json 备份 导出") { backupExportLauncher.launch("atomind-backup.json") },
        SearchItem(stringResource(R.string.settings_backup_import), stringResource(R.string.settings_backup_import_hint), "backup restore import 恢复 备份 导入") { backupImportLauncher.launch(arrayOf("application/json", "*/*")) },
        SearchItem(stringResource(R.string.settings_about), "v" + BuildConfig.VERSION_NAME, "about version update 关于 版本") { vm.navigate(Screen.About) }
    ) + if (settings.rpEnabled && !settings.rpUninstalled) {
        listOf(SearchItem(stringResource(R.string.rp_library_title), "${state.rpCards.size} · ${state.rpWorldBooks.size}", "rp tavern card lorebook worldbook 酒馆 角色卡 世界书") { vm.navigate(Screen.RpLibrary) })
    } else { emptyList() } + if (settings.moduleMemoryEnabled) {
        listOf(SearchItem(stringResource(R.string.settings_memory_title), if (settings.agentMemoryEnabled) stringResource(R.string.settings_memory_entry_on_fmt, state.memories.size) else stringResource(R.string.settings_memory_entry_off), "memory long term 记忆 长期") { vm.navigate(Screen.Memory) })
    } else { emptyList() } + if (settings.moduleSkillsEnabled) {
        listOf(SearchItem(stringResource(R.string.skills_page_title), "${state.skills.count { it.enabled }} / ${state.skills.size}", "skill agent markdown 技能 插件") { vm.navigate(Screen.Skills) })
    } else { emptyList() } + if (settings.sandboxEnabled && !settings.sandboxDeleted) {
        listOf(SearchItem(stringResource(R.string.sandbox_title), sandboxEntrySubtitle(state), "sandbox linux bash python rootfs 沙盒 隔离") { vm.navigate(Screen.Sandbox) })
    } else emptyList()

    val q = searchQuery.trim()
    val filteredItems = if (q.isEmpty()) emptyList() else allSearchItems.filter {
        it.title.contains(q, ignoreCase = true) ||
            it.subtitle.contains(q, ignoreCase = true) ||
            it.keywords.contains(q, ignoreCase = true)
    }

    AtomindPage(
        title = stringResource(R.string.settings_title),
        onBack = { vm.back() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Inline settings search bar (searches pages, API categories, and common keywords).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceSunken)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "搜索设置项（如 语音、搜索、沙盒、外观）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textTertiary
                            )
                        }
                        inner()
                    }
                )
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { searchQuery = "" }
                    )
                }
            }

            if (q.isNotEmpty()) {
                if (filteredItems.isEmpty()) {
                    Text(
                        text = "没有找到匹配的设置项",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textTertiary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                    )
                } else {
                    SettingsCard {
                        filteredItems.forEachIndexed { idx, item ->
                            if (idx > 0) SettingsDivider()
                            NavRow(
                                title = item.title,
                                subtitle = item.subtitle,
                                onClick = item.onClick
                            )
                        }
                    }
                }
            } else {
            SettingsCard {
                SettingsRow(
                    title = settings.userNickname.trim().ifEmpty { stringResource(R.string.settings_profile_title) },
                    subtitle = stringResource(R.string.settings_profile_entry_subtitle),
                    leading = {
                        UserAvatar(
                            path = settings.userAvatarPath,
                            name = settings.userNickname,
                            size = 36.dp
                        )
                    },
                    onClick = { vm.navigate(Screen.Profile(fromSettings = true)) },
                    trailing = {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_language),
                    subtitle = stringResource(languageLabelRes(settings.language)),
                    onClick = { vm.navigate(Screen.Language) }
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_appearance),
                    subtitle = listOf(
                        stringResource(designStyleLabelRes(designStyle)),
                        stringResource(
                            when (themeMode) {
                                ThemeMode.LIGHT -> R.string.theme_light
                                ThemeMode.DARK -> R.string.theme_dark
                                ThemeMode.SYSTEM -> R.string.theme_system
                            }
                        )
                    ).joinToString(" · "),
                    onClick = { vm.navigate(Screen.Appearance) }
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_auto_compact),
                    subtitle = stringResource(R.string.settings_auto_compact_hint),
                    checked = settings.autoCompact,
                    onCheckedChange = { vm.setAutoCompact(it) }
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_chat),
                    subtitle = stringResource(R.string.settings_chat_subtitle),
                    onClick = { vm.navigate(Screen.ChatSettings) }
                )
                if (settings.moduleMemoryEnabled) {
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.settings_memory_title),
                        subtitle = if (settings.agentMemoryEnabled) {
                            stringResource(R.string.settings_memory_entry_on_fmt, state.memories.size)
                        } else {
                            stringResource(R.string.settings_memory_entry_off)
                        },
                        onClick = { vm.navigate(Screen.Memory) }
                    )
                }
                if (settings.moduleSkillsEnabled) {
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.skills_page_title),
                        subtitle = "${state.skills.count { it.enabled }} / ${state.skills.size}",
                        onClick = { vm.navigate(Screen.Skills) }
                    )
                }
                if (settings.sandboxEnabled && !settings.sandboxDeleted) {
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.sandbox_title),
                        subtitle = sandboxEntrySubtitle(state),
                        onClick = { vm.navigate(Screen.Sandbox) }
                    )
                }
                SettingsDivider()
                NavRow(
                    title = "插件与模块化",
                    subtitle = "装载 / 停用 / 卸载可选模块",
                    onClick = { vm.navigate(Screen.Modules) }
                )
                if (settings.rpEnabled && !settings.rpUninstalled) {
                    SettingsDivider()
                    NavRow(
                        title = stringResource(R.string.rp_library_title),
                        subtitle = "${state.rpCards.size} · ${state.rpWorldBooks.size}",
                        onClick = { vm.navigate(Screen.RpLibrary) }
                    )
                }
            }

            SettingsCard {
                NavRow(
                    title = stringResource(R.string.settings_providers),
                    subtitle = stringResource(R.string.providers_count_fmt, settings.providers.size),
                    onClick = { vm.navigate(Screen.Providers) }
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.prompts_page_title),
                    subtitle = stringResource(
                        R.string.prompts_entry_subtitle,
                        settings.systemPromptPresets.size
                    ),
                    onClick = { vm.navigate(Screen.SystemPrompts) }
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_import),
                    subtitle = stringResource(R.string.settings_import_hint),
                    onClick = {
                        importLauncher.launch(
                            arrayOf("application/json", "text/plain", "text/markdown", "*/*")
                        )
                    }
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_backup_export),
                    subtitle = stringResource(R.string.settings_backup_export_hint),
                    onClick = {
                        backupExportLauncher.launch("atomind-backup.json")
                    }
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_backup_import),
                    subtitle = stringResource(R.string.settings_backup_import_hint),
                    onClick = {
                        backupImportLauncher.launch(arrayOf("application/json", "*/*"))
                    }
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_about),
                    onClick = { vm.navigate(Screen.About) }
                )
            }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Atomind · v" + BuildConfig.VERSION_NAME,
                style = MaterialTheme.typography.bodySmall,
                color = palette.accent
            )
        }
    }

}

/** Label above one appearance control. */
@Composable
internal fun ControlBlock(label: String, content: @Composable () -> Unit) {
    val palette = LocalAtomindPalette.current
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}
