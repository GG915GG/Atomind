package com.atomind.chat.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atomind.chat.R
import com.atomind.chat.ui.design.AtomindMotion
import androidx.compose.foundation.shape.RoundedCornerShape

val LocalAtomindPalette: ProvidableCompositionLocal<AtomindPalette> = staticCompositionLocalOf {
    warmLightPalette()
}

val LocalDesignStyle: ProvidableCompositionLocal<DesignStyle> = staticCompositionLocalOf {
    DesignStyle.WARM
}

val LocalAccentKey = staticCompositionLocalOf { AccentKey.ORANGE }

/** Editorial Noto Serif SC subset bundled for home greetings and top-level headings. */
val AtomindSerifFont: FontFamily = FontFamily(
    Font(R.font.noto_serif_sc_regular, FontWeight.Normal),
    Font(R.font.noto_serif_sc_regular, FontWeight.Medium),
    Font(R.font.noto_serif_sc_semibold, FontWeight.SemiBold),
    Font(R.font.noto_serif_sc_semibold, FontWeight.Bold)
)

object AtomindDimens {
    val gutter = 16.dp
    val gutterSmall = 12.dp
    val bubbleRadius = 22.dp
    val bubbleRadiusTail = 7.dp
    val fieldRadius = 28.dp
    val cardRadius = 20.dp
    val sheetRadius = 30.dp
    val chipRadius = 999.dp
    val menuRadius = 22.dp
    val hairline = 0.75.dp
    val sendButton = 40.dp
    val iconButton = 40.dp
    val topBarButton = 42.dp
    val minTouch = 48.dp
    val contentMaxWidth = 720.dp
    val squircleSmoothing = 0.6f
}

private val atomindTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = AtomindSerifFont,
        fontWeight = FontWeight.Normal,
        fontSize = 30.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = AtomindSerifFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = AtomindSerifFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.15).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = AtomindSerifFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.05.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.15.sp
    )
)

/** Continuous G2 squircle shapes shared across Material containers and custom surfaces. */
private val atomindShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AtomindTheme(
    style: DesignStyle = DesignStyle.WARM,
    mode: ThemeMode = ThemeMode.SYSTEM,
    accent: AccentKey = AccentKey.ORANGE,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val raw = buildPalette(style = style, dark = dark, pureBlack = pureBlack)
    val palette = raw.animated()

    val scheme = if (dark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceElevated,
            surfaceContainerHighest = palette.surfaceElevated,
            outline = palette.border,
            outlineVariant = palette.borderStrong,
            error = palette.danger,
            onError = Color.White,
            scrim = palette.scrim
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surfaceElevated,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surface,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceElevated,
            surfaceContainerHighest = palette.surfaceElevated,
            outline = palette.border,
            outlineVariant = palette.borderStrong,
            error = palette.danger,
            onError = Color.White,
            scrim = palette.scrim
        )
    }

    CompositionLocalProvider(
        LocalAtomindPalette provides palette,
        LocalDesignStyle provides style,
        LocalAccentKey provides accent
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = atomindTypography,
            shapes = atomindShapes,
            content = content
        )
    }
}

object AtomindColors {
    val palette: AtomindPalette
        @Composable get() = LocalAtomindPalette.current

    val style: DesignStyle
        @Composable get() = LocalDesignStyle.current
}

@Composable
private fun AtomindPalette.animated(): AtomindPalette {
    val spec = tween<Color>(durationMillis = AtomindMotion.ThemeCrossfadeMs, easing = AtomindMotion.EmphasizedStandard)
    @Composable
    fun anim(target: Color, label: String): Color =
        animateColorAsState(targetValue = target, animationSpec = spec, label = label).value

    return copy(
        background = anim(background, "bg"),
        surface = anim(surface, "surface"),
        surfaceElevated = anim(surfaceElevated, "surfaceElevated"),
        surfaceSunken = anim(surfaceSunken, "surfaceSunken"),
        border = anim(border, "border"),
        borderStrong = anim(borderStrong, "borderStrong"),
        textPrimary = anim(textPrimary, "textPrimary"),
        textSecondary = anim(textSecondary, "textSecondary"),
        textTertiary = anim(textTertiary, "textTertiary"),
        accent = anim(accent, "accent"),
        onAccent = anim(onAccent, "onAccent"),
        accentSoft = anim(accentSoft, "accentSoft"),
        userBubble = anim(userBubble, "userBubble"),
        userBubbleText = anim(userBubbleText, "userBubbleText"),
        codeBackground = anim(codeBackground, "codeBackground"),
        codeText = anim(codeText, "codeText"),
        danger = anim(danger, "danger"),
        success = anim(success, "success"),
        warning = anim(warning, "warning"),
        thinkingBackground = anim(thinkingBackground, "thinkingBackground"),
        scrim = anim(scrim, "scrim"),
        dividerSubtle = anim(dividerSubtle, "dividerSubtle"),
        drawerBackground = anim(drawerBackground, "drawerBackground"),
        sheetBackground = anim(sheetBackground, "sheetBackground"),
        auroraStart = anim(auroraStart, "auroraStart"),
        auroraMid = anim(auroraMid, "auroraMid"),
        auroraEnd = anim(auroraEnd, "auroraEnd"),
        greetingGlow = anim(greetingGlow, "greetingGlow"),
        glassTint = anim(glassTint, "glassTint"),
        glassTintStrong = anim(glassTintStrong, "glassTintStrong"),
        glassHighlightTop = anim(glassHighlightTop, "glassHighlightTop"),
        glassHighlightBottom = anim(glassHighlightBottom, "glassHighlightBottom"),
        glassBorder = anim(glassBorder, "glassBorder"),
        glassShadow = anim(glassShadow, "glassShadow"),
        inlineCodeBackground = anim(inlineCodeBackground, "inlineCodeBackground"),
        inlineCodeText = anim(inlineCodeText, "inlineCodeText"),
        codeKeyword = anim(codeKeyword, "codeKeyword"),
        codeString = anim(codeString, "codeString"),
        codeNumber = anim(codeNumber, "codeNumber"),
        codeComment = anim(codeComment, "codeComment"),
        codeFunction = anim(codeFunction, "codeFunction"),
        codeType = anim(codeType, "codeType")
    )
}