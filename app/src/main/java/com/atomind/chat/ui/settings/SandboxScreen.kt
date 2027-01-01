package com.atomind.chat.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atomind.chat.R
import com.atomind.chat.data.sandbox.LinuxSandbox
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

/** Formats a byte count as "12.3 MB" using the shared sandbox size format. */
@Composable
internal fun sandboxSizeText(bytes: Long): String =
    stringResource(R.string.sandbox_size_fmt, bytes.toFloat() / (1024f * 1024f))

/** One-line status for the Settings entry row, derived from the live rootfs state. */
@Composable
internal fun sandboxEntrySubtitle(state: AppUiState): String {
    val context = LocalContext.current
    val settings = state.settings
    val status = remember(
        settings.sandboxEnabled,
        settings.sandboxDeleted,
        state.sandboxDownloading,
        state.sandboxInstalledBytes,
        state.sandboxError
    ) {
        LinuxSandbox.status(context, settings.sandboxEnabled, settings.sandboxDeleted)
    }
    return when (status) {
        LinuxSandbox.Status.DOWNLOADING -> stringResource(R.string.sandbox_entry_downloading)
        LinuxSandbox.Status.DISABLED -> stringResource(R.string.sandbox_entry_disabled)
        LinuxSandbox.Status.READY -> stringResource(
            R.string.sandbox_entry_ready_fmt,
            sandboxSizeText(state.sandboxInstalledBytes)
        )
        LinuxSandbox.Status.ERROR -> stringResource(R.string.sandbox_entry_error)
        LinuxSandbox.Status.NOT_INSTALLED -> stringResource(R.string.sandbox_entry_not_installed)
    }
}

/**
 * Settings page for the built-in Linux sandbox module.
 *
 * The rootfs ships in the APK and is enabled by default. Users may disable it (keeps the files),
 * delete it to free ~54 MB, and later restore it from a configurable repository URL or from the
 * bundled asset when the APK still carries one.
 */
@Composable
fun SandboxScreen(vm: AppViewModel, state: AppUiState) {
    val palette = LocalAtomindPalette.current
    val context = LocalContext.current
    val settings = state.settings
    var urlText by remember { mutableStateOf(settings.sandboxRootfsUrl) }
    var confirmingDelete by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.refreshSandboxInfo() }

    val status = remember(
        settings.sandboxEnabled,
        settings.sandboxDeleted,
        state.sandboxDownloading,
        state.sandboxInstalledBytes,
        state.sandboxError
    ) {
        LinuxSandbox.status(context, settings.sandboxEnabled, settings.sandboxDeleted)
    }
    val busy = state.sandboxDownloading

    AtomindPage(
        title = stringResource(R.string.sandbox_title),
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
            // ------------------------------------------------ current status
            SettingsCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AtomindDimens.gutter, vertical = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sandbox_status_section),
                        color = palette.textTertiary,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 0.6.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when (status) {
                            LinuxSandbox.Status.DOWNLOADING ->
                                stringResource(R.string.sandbox_status_downloading)
                            LinuxSandbox.Status.DISABLED ->
                                stringResource(R.string.sandbox_status_disabled)
                            LinuxSandbox.Status.READY -> stringResource(
                                R.string.sandbox_status_ready_fmt,
                                sandboxSizeText(state.sandboxInstalledBytes)
                            )
                            LinuxSandbox.Status.ERROR ->
                                stringResource(R.string.sandbox_status_error)
                            LinuxSandbox.Status.NOT_INSTALLED ->
                                stringResource(R.string.sandbox_status_not_installed)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = when (status) {
                            LinuxSandbox.Status.READY -> palette.success
                            LinuxSandbox.Status.ERROR -> palette.danger
                            else -> palette.textPrimary
                        }
                    )
                    if (status == LinuxSandbox.Status.NOT_INSTALLED &&
                        state.sandboxInstalledBytes > 0L
                    ) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = sandboxSizeText(state.sandboxInstalledBytes),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                    if (busy) {
                        Spacer(Modifier.height(12.dp))
                        val pct = state.sandboxProgress.coerceIn(0, 100)
                        val barModifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                        if (pct <= 0) {
                            // Asset extraction cannot report byte progress; show an indeterminate bar.
                            LinearProgressIndicator(
                                modifier = barModifier,
                                color = palette.accent,
                                trackColor = palette.surfaceSunken
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                modifier = barModifier,
                                color = palette.accent,
                                trackColor = palette.surfaceSunken
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                    state.sandboxError?.takeIf { it.isNotBlank() }?.let { message ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.danger
                        )
                    }
                }
            }

            // ------------------------------------------------ enable switch
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.sandbox_enabled_title),
                    subtitle = stringResource(R.string.sandbox_enabled_hint),
                    checked = settings.sandboxEnabled,
                    onCheckedChange = { vm.setSandboxEnabled(it) }
                )
                SettingsDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Shell 命令权限",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary
                    )
                    ChoiceChips(
                        options = listOf("禁止", "自动（辅助模型审批）", "完全"),
                        selectedIndex = when (settings.shellPermissionMode) {
                            "off" -> 0
                            "auto" -> 1
                            else -> 2
                        },
                        onSelect = { idx ->
                            vm.setShellPermissionMode(when (idx) { 0 -> "off"; 1 -> "auto"; else -> "full" })
                        },
                        columns = 3
                    )
                    Text(
                        text = when (settings.shellPermissionMode) {
                            "off" -> "禁止：模型无法执行任何 bash / Shizuku Shell 命令。"
                            "auto" -> "自动：先拦截明显高危特征，再交由辅助模型（设置 → 聊天）审批风险命令。"
                            else -> "完全：模型可直接执行沙盒/Shell 命令，免审批。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                }
                SettingsDivider()
                SwitchRow(
                    title = "会话工作区相互隔离",
                    subtitle = if (settings.sandboxIsolateSessions) {
                        "当前：每个对话拥有独立的 /workspace 目录"
                    } else {
                        "当前：所有对话共用同一个 /workspace 目录"
                    },
                    checked = settings.sandboxIsolateSessions,
                    onCheckedChange = { vm.setSandboxIsolateSessions(it) }
                )
                SettingsDivider()
                var shizukuRefreshKey by remember { mutableStateOf(0) }
                val shizukuStatus = remember(settings.shizukuShellEnabled, shizukuRefreshKey) {
                    com.atomind.chat.data.sandbox.ShizukuShell.status(context)
                }
                SwitchRow(
                    title = "Shizuku 宿主机 Shell（实验性）",
                    subtitle = com.atomind.chat.data.sandbox.ShizukuShell.statusMessage(context, shizukuStatus),
                    checked = settings.shizukuShellEnabled,
                    onCheckedChange = { vm.setShizukuShellEnabled(it) }
                )
                if (settings.shizukuShellEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecondaryButton(
                            text = if (shizukuStatus == com.atomind.chat.data.sandbox.ShizukuShell.Status.READY) "已授权（重新检测）" else "申请 Shizuku 权限",
                            onClick = {
                                vm.requestShizukuPermission()
                                shizukuRefreshKey++
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (com.atomind.chat.data.sandbox.ShizukuShell.isPackageInstalled(context)) {
                            SecondaryButton(
                                text = "打开 Shizuku",
                                onClick = { com.atomind.chat.data.sandbox.ShizukuShell.openShizukuApp(context) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (!settings.sandboxEnabled) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SquircleShape(AtomindDimens.cardRadius),
                    color = palette.accentSoft,
                    border = BorderStroke(AtomindDimens.hairline, palette.border)
                ) {
                    Text(
                        text = stringResource(R.string.sandbox_disabled_banner),
                        modifier = Modifier.padding(
                            horizontal = AtomindDimens.gutter,
                            vertical = 12.dp
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            // ------------------------------------------------ restore source
            SettingsSectionLabel(stringResource(R.string.sandbox_restore_section))
            SettingsCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    AtomindTextField(
                        value = urlText,
                        onValueChange = {
                            urlText = it
                            vm.setSandboxRootfsUrl(it)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.sandbox_url_label)) },
                        singleLine = true,
                        enabled = !busy
                    )
                    FieldHint(stringResource(R.string.sandbox_url_hint))
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(
                        text = if (busy) {
                            stringResource(R.string.sandbox_downloading_button)
                        } else {
                            stringResource(R.string.sandbox_download_button)
                        },
                        onClick = { vm.downloadSandboxRootfs() },
                        enabled = !busy
                    )
                    // Offer the bundled package when there is no usable rootfs to overwrite.
                    if (state.sandboxHasAsset && (settings.sandboxDeleted || status != LinuxSandbox.Status.READY)) {
                        Spacer(Modifier.height(10.dp))
                        SecondaryButton(
                            text = stringResource(R.string.sandbox_restore_asset_button),
                            onClick = { vm.restoreBundledSandbox() },
                            enabled = !busy
                        )
                        FieldHint(stringResource(R.string.sandbox_restore_asset_hint))
                    }
                }
            }

            // ------------------------------------------------ delete
            SettingsCard {
                DangerRow(
                    text = stringResource(R.string.sandbox_delete_button),
                    onClick = { confirmingDelete = true }
                )
            }

            Text(
                text = stringResource(R.string.sandbox_footer_note),
                modifier = Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary
            )
        }
    }

    if (confirmingDelete) {
        ConfirmDialog(
            title = stringResource(R.string.sandbox_delete_confirm_title),
            body = stringResource(R.string.sandbox_delete_confirm_body),
            confirmText = stringResource(R.string.sandbox_delete_button),
            onConfirm = {
                confirmingDelete = false
                vm.deleteSandboxRootfs(clearSessions = false)
            },
            onDismiss = { confirmingDelete = false },
            destructive = true
        )
    }
}
