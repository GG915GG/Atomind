package com.atomind.chat.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.atomind.chat.data.provider.ServicePreset
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.theme.LocalAtomindPalette

/**
 * Compact LLM-provider-style preset catalog shared by TTS, ASR, and Search settings.
 * Tapping any preset fills its route, base URL, default model, and default voice.
 */
@Composable
internal fun ServicePresetSection(
    title: String,
    presets: List<ServicePreset>,
    activeRoute: String,
    activeBaseUrl: String,
    onSelect: (ServicePreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsSectionLabel(title)
        SettingsCard {
            presets.forEachIndexed { idx, preset ->
                if (idx > 0) SettingsDivider()
                val selected = preset.route == activeRoute &&
                    (preset.baseUrl.isBlank() || activeBaseUrl.isBlank() ||
                        activeBaseUrl.trimEnd('/').equals(preset.baseUrl.trimEnd('/'), ignoreCase = true))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            tap()
                            onSelect(preset)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TagPill(preset.protocolTag)
                            if (!preset.needsKey) {
                                Text(
                                    text = "免 Key / 复用",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent
                                )
                            }
                        }
                        val meta = buildString {
                            if (preset.baseUrl.isNotBlank()) append(preset.baseUrl)
                            if (preset.defaultModel.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(preset.defaultModel)
                            }
                            if (preset.note.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(preset.note)
                            }
                        }
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}