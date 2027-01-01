package com.atomind.chat.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atomind.chat.R
import com.atomind.chat.ui.design.AtomindCirclePressIndication
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette

/** Haptics can be switched off in settings; every visible control honours this flag. */
val LocalHapticsEnabled = staticCompositionLocalOf { true }

/** When false the brand atom stays calm unless a turn is thinking or the mic is live. */
val LocalAtomSpinAlways = staticCompositionLocalOf { false }

/** Fire one short tactile tick so a tap is felt as well as visually depressed. */
@Composable
fun rememberTapFeedback(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    val enabled = LocalHapticsEnabled.current
    return remember(enabled, haptics) {
        {
            if (enabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
}

/** Kept only for rare surfaces that deliberately opt out of press animation. */
private class NoIndicationImpl : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}
    override fun equals(other: Any?): Boolean = other is NoIndicationImpl
    override fun hashCode(): Int = NoIndicationImpl::class.hashCode()
}

val NoIndication: IndicationNodeFactory = NoIndicationImpl()

/** Circular icon button with tactile micro-scale press feedback. */
@Composable
fun AtomindIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalAtomindPalette.current.textSecondary,
    size: Dp = AtomindDimens.iconButton,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    background: Color = Color.Transparent
) {
    val interaction = remember { MutableInteractionSource() }
    val tap = rememberTapFeedback()
    val animatedBg by animateColorAsState(
        targetValue = background,
        animationSpec = tween(AtomindMotion.QuickMs, easing = AtomindMotion.EmphasizedStandard),
        label = "iconBtnBg"
    )
    val animatedTint by animateColorAsState(
        targetValue = if (enabled) tint else tint.copy(alpha = 0.35f),
        animationSpec = tween(AtomindMotion.QuickMs, easing = AtomindMotion.EmphasizedStandard),
        label = "iconBtnTint"
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(animatedBg)
            .clickable(
                interactionSource = interaction,
                indication = AtomindCirclePressIndication,
                enabled = enabled,
                onClick = { tap(); onClick() }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = animatedTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/** Single unified top bar shared across chat sub-screens and settings screens. */
@Composable
fun AtomindTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            AtomindIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                onClick = onBack,
                tint = palette.textPrimary,
                size = AtomindDimens.topBarButton,
                iconSize = 20.dp,
                background = palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.72f else 0.90f)
            )
            Spacer(Modifier.width(10.dp))
        } else if (leading != null) {
            leading()
            Spacer(Modifier.width(8.dp))
        } else {
            Spacer(Modifier.width(6.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = actions
        )
    }
}

@Composable
fun AtomindPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    val shape = SquircleShape(AtomindDimens.cardRadius)
    val bg by animateColorAsState(
        targetValue = if (enabled) palette.accent else palette.surfaceSunken,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "primaryBtnBg"
    )
    val fg by animateColorAsState(
        targetValue = if (enabled) palette.onAccent else palette.textTertiary,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "primaryBtnFg"
    )
    Surface(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(shape)
            .clickable(enabled = enabled, onClick = { tap(); onClick() }),
        shape = shape,
        color = bg,
        contentColor = fg
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

/** Rounded pill used for model, effort, and filter chips with animated color states. */
@Composable
fun AtomindPill(
    text: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    emphasized: Boolean = false,
    leading: (@Composable () -> Unit)? = null
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    val active = emphasized || selected
    val bg by animateColorAsState(
        targetValue = if (active) palette.accentSoft else palette.surface,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "pillBg"
    )
    val fg by animateColorAsState(
        targetValue = if (active) palette.accent else palette.textSecondary,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "pillFg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) palette.accent.copy(alpha = 0.35f) else palette.border,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "pillBorder"
    )
    val shape = SquircleShape.Capsule
    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = { tap(); onClick() }) else Modifier),
        shape = shape,
        color = bg,
        border = BorderStroke(AtomindDimens.hairline, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leading != null) {
                leading()
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Editorial empty state with serif headline and breathing icon slot. */
@Composable
fun AtomindEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit = {}
) {
    val palette = LocalAtomindPalette.current
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(Modifier.height(22.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = palette.textPrimary,
            textAlign = TextAlign.Center
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Clean section label without forced Latin uppercasing (looks much calmer in CJK UI). */
@Composable
fun AtomindSectionLabel(text: String, modifier: Modifier = Modifier) {
    val palette = LocalAtomindPalette.current
    Text(
        text = text,
        modifier = modifier.padding(start = 6.dp, top = 6.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.25.sp
        ),
        color = palette.textTertiary
    )
}

@Composable
fun AtomindDivider(modifier: Modifier = Modifier) {
    val palette = LocalAtomindPalette.current
    Box(modifier = modifier.fillMaxWidth().height(AtomindDimens.hairline).background(palette.dividerSubtle))
}

@Composable
fun RowDivider(startIndent: Dp = AtomindDimens.gutter) {
    val palette = LocalAtomindPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(AtomindDimens.hairline)
            .background(palette.dividerSubtle)
    )
}

@Composable
fun AtomindCard(
    modifier: Modifier = Modifier,
    color: Color = LocalAtomindPalette.current.surface,
    content: @Composable () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = SquircleShape(AtomindDimens.cardRadius),
        color = color,
        border = BorderStroke(AtomindDimens.hairline, palette.border)
    ) { content() }
}

@Composable
fun AtomindDialogSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = SquircleShape(AtomindDimens.sheetRadius),
        color = palette.sheetBackground,
        border = BorderStroke(AtomindDimens.hairline, palette.border)
    ) { content() }
}

@Composable
fun AtomindContentWidth(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = AtomindDimens.contentMaxWidth).fillMaxWidth()) { content() }
    }
}

@Composable
fun AtomindOutlinedBox(
    modifier: Modifier = Modifier,
    color: Color = LocalAtomindPalette.current.border,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = SquircleShape(AtomindDimens.cardRadius),
        color = Color.Transparent,
        border = BorderStroke(AtomindDimens.hairline, color)
    ) { content() }
}

/**
 * Auto-read speaker glyph with three arcs when enabled and a clean diagonal slash when muted.
 */
@Composable
fun AutoSpeakIcon(enabled: Boolean, tint: Color, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.075f).coerceAtLeast(1.4f)
        val speaker = Path().apply {
            moveTo(w * 0.16f, h * 0.40f)
            lineTo(w * 0.32f, h * 0.40f)
            lineTo(w * 0.50f, h * 0.23f)
            lineTo(w * 0.50f, h * 0.77f)
            lineTo(w * 0.32f, h * 0.60f)
            lineTo(w * 0.16f, h * 0.60f)
            close()
        }
        if (enabled) {
            drawPath(speaker, tint.copy(alpha = 0.16f))
        }
        drawPath(
            path = speaker,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        if (enabled) {
            val c = Offset(w * 0.53f, h * 0.50f)
            listOf(0.18f, 0.31f).forEach { frac ->
                val r = this.size.minDimension * frac
                drawArc(
                    color = tint,
                    startAngle = -46f,
                    sweepAngle = 92f,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        } else {
            // Clean small cross to the right of the speaker cone (no harsh slash through the body).
            val cx = w * 0.73f
            val cy = h * 0.50f
            val d = w * 0.095f
            drawLine(tint, Offset(cx - d, cy - d), Offset(cx + d, cy + d), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(tint, Offset(cx + d, cy - d), Offset(cx - d, cy + d), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}