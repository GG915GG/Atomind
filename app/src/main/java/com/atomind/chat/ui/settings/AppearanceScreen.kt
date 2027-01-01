package com.atomind.chat.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AccentKey
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.buildPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

/**
 * Dual-dimension Appearance page:
 * 1. Design Language: WARM (Claude paper/charcoal) vs AURORA (Gemini crisp/pure-black glow)
 * 2. Brightness Mode: System / Light / Dark
 * Plus Warm pure-black option and shared atom idle animation switch.
 */
@Composable
fun AppearanceScreen(vm: AppViewModel, state: AppUiState) {
    val settings = state.settings
    val palette = LocalAtomindPalette.current
    val activeStyle = DesignStyle.fromKey(settings.designStyle)
    val themeModes = listOf("SYSTEM", "LIGHT", "DARK")
    val themeIndex = themeModes.indexOf(settings.themeMode.uppercase()).coerceAtLeast(0)

    AtomindPage(
        title = stringResource(R.string.settings_appearance),
        onBack = { vm.back() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 18.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Design style side-by-side preview selector
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionLabel(stringResource(R.string.settings_design_style))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StylePreviewCard(
                        style = DesignStyle.WARM,
                        title = stringResource(R.string.settings_design_style_warm),
                        subtitle = stringResource(R.string.settings_design_style_warm_desc),
                        isDarkPreview = palette.isDark,
                        selected = activeStyle == DesignStyle.WARM,
                        onClick = { vm.setDesignStyle(DesignStyle.WARM.storageKey) },
                        modifier = Modifier.weight(1f)
                    )
                    StylePreviewCard(
                        style = DesignStyle.AURORA,
                        title = stringResource(R.string.settings_design_style_aurora),
                        subtitle = stringResource(R.string.settings_design_style_aurora_desc),
                        isDarkPreview = palette.isDark,
                        selected = activeStyle == DesignStyle.AURORA,
                        onClick = { vm.setDesignStyle(DesignStyle.AURORA.storageKey) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Brightness mode card
            SettingsCard {
                Column(
                    modifier = Modifier.padding(AtomindDimens.gutter),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    ThemeSlider(
                        options = listOf(
                            stringResource(R.string.theme_system),
                            stringResource(R.string.theme_light),
                            stringResource(R.string.theme_dark)
                        ),
                        selectedIndex = themeIndex,
                        onSelect = { index -> vm.setThemeMode(themeModes[index]) }
                    )
                }
            }

            // Additional toggles
            SettingsCard {

                SwitchRow(
                    title = stringResource(R.string.atom_spin_always),
                    subtitle = stringResource(R.string.atom_spin_always_hint),
                    checked = settings.atomSpinAlways,
                    onCheckedChange = { vm.setAtomSpinAlways(it) }
                )
            }
        }
    }
}

@Composable
private fun StylePreviewCard(
    style: DesignStyle,
    title: String,
    subtitle: String,
    isDarkPreview: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activePalette = LocalAtomindPalette.current
    val preview = buildPalette(style = style, dark = isDarkPreview)
    val tap = rememberTapFeedback()
    val borderColor by animateColorAsState(
        targetValue = if (selected) activePalette.accent else activePalette.border,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "styleCardBorder"
    )
    val shape = SquircleShape(22.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable { tap(); onClick() },
        shape = shape,
        color = activePalette.surface,
        border = BorderStroke(if (selected) 1.75.dp else AtomindDimens.hairline, borderColor)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Mini live theme preview screen
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(SquircleShape(14.dp))
                    .background(preview.background)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (style == DesignStyle.WARM) {
                        // Faithful Claude canvas: neutral graphite (#181818) in dark, warm paper
                        // (#FAF9F5) in light — no yellow/brown gradient wash.
                        drawRect(color = preview.background)
                    }
                    if (style == DesignStyle.AURORA) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    preview.auroraStart.copy(alpha = if (isDarkPreview) 0.58f else 0.28f),
                                    preview.auroraMid.copy(alpha = if (isDarkPreview) 0.30f else 0.14f),
                                    Color.Transparent
                                ),
                                center = Offset(w * 0.55f, h * 1.0f),
                                radius = w * 0.72f
                            ),
                            radius = w * 0.72f,
                            center = Offset(w * 0.55f, h * 1.0f)
                        )
                    }
                    // Mini user bubble
                    drawRoundRect(
                        color = preview.userBubble,
                        topLeft = Offset(w * 0.42f, h * 0.18f),
                        size = Size(w * 0.48f, h * 0.20f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    // Mini AI text lines
                    drawRoundRect(
                        color = preview.textSecondary.copy(alpha = 0.55f),
                        topLeft = Offset(w * 0.10f, h * 0.48f),
                        size = Size(w * 0.68f, h * 0.06f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = preview.textTertiary.copy(alpha = 0.45f),
                        topLeft = Offset(w * 0.10f, h * 0.60f),
                        size = Size(w * 0.46f, h * 0.06f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    // Mini glass composer pill
                    drawRoundRect(
                        color = preview.glassTintStrong,
                        topLeft = Offset(w * 0.08f, h * 0.75f),
                        size = Size(w * 0.84f, h * 0.17f),
                        cornerRadius = CornerRadius(18f, 18f)
                    )
                    drawCircle(
                        color = preview.accent,
                        radius = h * 0.055f,
                        center = Offset(w * 0.84f, h * 0.835f)
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = preview.accent,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(preview.accent)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = activePalette.textPrimary,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = activePalette.textSecondary,
                maxLines = 2
            )
        }
    }
}

internal fun designStyleLabelRes(style: DesignStyle): Int = when (style) {
    DesignStyle.WARM -> R.string.settings_design_style_warm
    DesignStyle.AURORA -> R.string.settings_design_style_aurora
}

internal fun languageLabelRes(tag: String): Int = when (tag) {
    "zh-CN" -> R.string.language_zh
    "en" -> R.string.language_en
    "ja" -> R.string.language_ja
    else -> R.string.language_system
}

internal fun accentLabelRes(key: AccentKey): Int = when (key) {
    AccentKey.GREEN -> R.string.accent_green
    AccentKey.BLUE -> R.string.accent_blue
    AccentKey.PURPLE -> R.string.accent_purple
    AccentKey.ROSE -> R.string.accent_rose
    AccentKey.ORANGE -> R.string.accent_orange
    AccentKey.TEAL -> R.string.accent_teal
    AccentKey.GOLD -> R.string.accent_gold
    AccentKey.GRAPHITE -> R.string.accent_graphite
}