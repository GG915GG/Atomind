package com.atomind.chat.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Parallel design language switch:
 * - WARM: Claude-inspired warm paper / warm charcoal editorial aesthetic with terracotta focal accent.
 * - AURORA: Gemini-inspired luminous clear / pure-black aesthetic with blue-violet-rose aurora glow.
 */
enum class DesignStyle(val storageKey: String) {
    WARM("warm"),
    AURORA("aurora");

    companion object {
        fun fromKey(key: String?): DesignStyle =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: WARM
    }
}

/** Retained for backwards compatibility with group member avatar colors and persisted settings. */
enum class AccentKey(val storageKey: String, val light: Long, val dark: Long) {
    GREEN("green", 0xFF10A37F, 0xFF19C37D),
    BLUE("blue", 0xFF2563EB, 0xFF6395FF),
    PURPLE("purple", 0xFF7C3AED, 0xFFA78BFA),
    ROSE("rose", 0xFFE11D48, 0xFFFB7185),
    ORANGE("orange", 0xFFD97757, 0xFFDE7E5D),
    TEAL("teal", 0xFF0D9488, 0xFF2DD4BF),
    GOLD("gold", 0xFFB45309, 0xFFE9C46A),
    GRAPHITE("graphite", 0xFF3F3F46, 0xFFA1A1AA);

    companion object {
        fun fromKey(key: String?): AccentKey =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: ORANGE
    }
}

enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: SYSTEM
    }
}

/**
 * Semantic design tokens across all 4 parallel themes (WARM/AURORA x Light/Dark).
 * Every surface, glass tint, border, code syntax color, and aurora stop is defined here.
 */
@Immutable
data class AtomindPalette(
    val style: DesignStyle,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSunken: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val userBubble: Color,
    val userBubbleText: Color,
    val codeBackground: Color,
    val codeText: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val thinkingBackground: Color,
    val scrim: Color,
    // --- New dual-language editorial & liquid-glass tokens ---
    val dividerSubtle: Color,
    val drawerBackground: Color,
    val sheetBackground: Color,
    val auroraStart: Color,
    val auroraMid: Color,
    val auroraEnd: Color,
    val greetingGlow: Color,
    val glassTint: Color,
    val glassTintStrong: Color,
    val glassHighlightTop: Color,
    val glassHighlightBottom: Color,
    val glassBorder: Color,
    val glassShadow: Color,
    val inlineCodeBackground: Color,
    val inlineCodeText: Color,
    val codeKeyword: Color,
    val codeString: Color,
    val codeNumber: Color,
    val codeComment: Color,
    val codeFunction: Color,
    val codeType: Color
)

internal fun buildPalette(
    style: DesignStyle,
    dark: Boolean,
    pureBlack: Boolean = false
): AtomindPalette = when (style) {
    DesignStyle.WARM -> if (dark) warmDarkPalette(pureBlack) else warmLightPalette()
    DesignStyle.AURORA -> if (dark) auroraDarkPalette() else auroraLightPalette()
}

/**
 * Claude official light palette — true warm off-white paper, never yellow/brown.
 * Anchored on Claude's published light tokens (#FAF9F5 canvas, #F0EEE6 sunken, #FFFFFF cards,
 * #141413 ink, #6C6A64 secondary) with the sampled terracotta #D97757 reserved for accents only.
 */
internal fun warmLightPalette(): AtomindPalette = AtomindPalette(
    style = DesignStyle.WARM,
    isDark = false,
    background = Color(0xFFFAF9F5),
    surface = Color(0xFFF0EEE6),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceSunken = Color(0xFFF0EEE6),
    border = Color(0x1A141413),
    borderStrong = Color(0x30141413),
    textPrimary = Color(0xFF141413),
    textSecondary = Color(0xFF6C6A64),
    textTertiary = Color(0xFF9A988F),
    accent = Color(0xFFD97757),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0x1FD97757),
    userBubble = Color(0xFFF0EEE6),
    userBubbleText = Color(0xFF141413),
    codeBackground = Color(0xFFF0EEE6),
    codeText = Color(0xFF1F1E1C),
    danger = Color(0xFFC53D32),
    success = Color(0xFF2F7D57),
    warning = Color(0xFFB56A1E),
    thinkingBackground = Color(0xFFF2F0E9),
    scrim = Color(0x52141413),
    dividerSubtle = Color(0x14141413),
    drawerBackground = Color(0xFFF0EEE6),
    sheetBackground = Color(0xFFFFFFFF),
    auroraStart = Color(0xFFD97757),
    auroraMid = Color(0xFFE8A47C),
    auroraEnd = Color(0xFFF2D2B6),
    greetingGlow = Color(0x2AD97757),
    glassTint = Color(0xE6FAF9F5),
    glassTintStrong = Color(0xF2FFFFFF),
    glassHighlightTop = Color(0xCCFFFFFF),
    glassHighlightBottom = Color(0x1F141413),
    glassBorder = Color(0x1F141413),
    glassShadow = Color(0x1A141413),
    inlineCodeBackground = Color(0xFFF0EEE6),
    inlineCodeText = Color(0xFF9F492D),
    codeKeyword = Color(0xFFB24C2E),
    codeString = Color(0xFF3A7152),
    codeNumber = Color(0xFF9A661F),
    codeComment = Color(0xFF8E8C84),
    codeFunction = Color(0xFF47628A),
    codeType = Color(0xFF835089)
)

/**
 * Claude Android dark palette — pixel-sampled from the user's Claude reference recording:
 * neutral graphite, NOT yellow/brown. Canvas #181818, cards/composer #1F1F1F, top-bar chrome
 * #2E2E2E, composer rim #3C3C3C, ink #F2F2F2, secondary #9F9F9F, placeholder #A2A2A2.
 * The terracotta #D97757 appears ONLY on the brand mark / accent / focused rim.
 */
internal fun warmDarkPalette(pureBlack: Boolean = false): AtomindPalette = AtomindPalette(
    style = DesignStyle.WARM,
    isDark = true,
    background = Color(0xFF191919),
    surface = Color(0xFF1F1F1F),
    surfaceElevated = Color(0xFF2F2F2F),
    surfaceSunken = Color(0xFF0B0B0B),
    border = Color(0x1AFFFFFF),
    borderStrong = Color(0x33FFFFFF),
    textPrimary = Color(0xFFF2F2F2),
    textSecondary = Color(0xFF9F9F9F),
    textTertiary = Color(0xFF8A8A8A),
    accent = Color(0xFFD97757),
    onAccent = Color(0xFF1F1F1F),
    accentSoft = Color(0x2BD97757),
    userBubble = Color(0xFF202D3E),
    userBubbleText = Color(0xFFF2F2F2),
    codeBackground = Color(0xFF121212),
    codeText = Color(0xFFE8E8E8),
    danger = Color(0xFFEF7A6F),
    success = Color(0xFF69C08B),
    warning = Color(0xFFE6A962),
    thinkingBackground = Color(0xFF1E1E1E),
    scrim = Color(0xA6000000),
    dividerSubtle = Color(0x14FFFFFF),
    drawerBackground = Color(0xFF111111),
    sheetBackground = Color(0xFF1F1F1F),
    auroraStart = Color(0xFFD97757),
    auroraMid = Color(0xFFC26A4E),
    auroraEnd = Color(0xFF6E4B39),
    greetingGlow = Color(0x26D97757),
    glassTint = Color(0xC21F1F1F),
    glassTintStrong = Color(0xDB242424),
    glassHighlightTop = Color(0x26FFFFFF),
    glassHighlightBottom = Color(0x12FFFFFF),
    glassBorder = Color(0x38FFFFFF),
    glassShadow = Color(0x88000000),
    inlineCodeBackground = Color(0xFF2A2A2A),
    inlineCodeText = Color(0xFFE5E5E5),
    codeKeyword = Color(0xFFEC9B7A),
    codeString = Color(0xFF9EC49E),
    codeNumber = Color(0xFFE4BC7F),
    codeComment = Color(0xFF7D7D7D),
    codeFunction = Color(0xFF8FB4DC),
    codeType = Color(0xFFCBA6DB)
)

/** Gemini-inspired crisp luminous light palette. */
internal fun auroraLightPalette(): AtomindPalette = AtomindPalette(
    style = DesignStyle.AURORA,
    isDark = false,
    background = Color(0xFFF6F8FC),
    surface = Color(0xFFECEFF6),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceSunken = Color(0xFFE3E8F2),
    border = Color(0x16141B2D),
    borderStrong = Color(0x2C141B2D),
    textPrimary = Color(0xFF121622),
    textSecondary = Color(0xFF566075),
    textTertiary = Color(0xFF8A94A8),
    accent = Color(0xFF1E5CE6),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0x1A1E5CE6),
    userBubble = Color(0xFFE6EBF5),
    userBubbleText = Color(0xFF121622),
    codeBackground = Color(0xFFEDF0F7),
    codeText = Color(0xFF1D2433),
    danger = Color(0xFFD93848),
    success = Color(0xFF1E9B63),
    warning = Color(0xFFD47B16),
    thinkingBackground = Color(0xFFEEF2FA),
    scrim = Color(0x4D0D1322),
    dividerSubtle = Color(0x11141B2D),
    drawerBackground = Color(0xFFF4F6FB),
    sheetBackground = Color(0xFFFFFFFF),
    auroraStart = Color(0xFF4285F4),
    auroraMid = Color(0xFF8E6CEF),
    auroraEnd = Color(0xFFD9658B),
    greetingGlow = Color(0x244285F4),
    glassTint = Color(0xFFF0F3FA),
    glassTintStrong = Color(0xFFFFFFFF),
    glassHighlightTop = Color(0x00FFFFFF),
    glassHighlightBottom = Color(0x00FFFFFF),
    glassBorder = Color(0x12141B2D),
    glassShadow = Color(0x14142240),
    inlineCodeBackground = Color(0xFFE4E9F4),
    inlineCodeText = Color(0xFF2855C9),
    codeKeyword = Color(0xFF6B46D9),
    codeString = Color(0xFF1E7E58),
    codeNumber = Color(0xFFB76015),
    codeComment = Color(0xFF8A94A8),
    codeFunction = Color(0xFF2364CC),
    codeType = Color(0xFFAA3B70)
)

/** Gemini-inspired pure-black aurora dark palette (true to user's reference video). */
internal fun auroraDarkPalette(): AtomindPalette = AtomindPalette(
    style = DesignStyle.AURORA,
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF1A1A1A),
    surfaceElevated = Color(0xFF1C1C1C),
    surfaceSunken = Color(0xFF121212),
    border = Color(0x12FFFFFF),
    borderStrong = Color(0x24FFFFFF),
    textPrimary = Color(0xFFF8F8F8),
    textSecondary = Color(0xFFAAAAAA),
    textTertiary = Color(0xFF9A9A9A),
    accent = Color(0xFF3486FE),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFF1A2866),
    userBubble = Color(0xFF121212),
    userBubbleText = Color(0xFFFFFFFF),
    codeBackground = Color(0xFF121212),
    codeText = Color(0xFFEAEAEA),
    danger = Color(0xFFFF6B7B),
    success = Color(0xFF4ADE98),
    warning = Color(0xFFFBBF49),
    thinkingBackground = Color(0xFF121212),
    scrim = Color(0xC2000000),
    dividerSubtle = Color(0x12FFFFFF),
    drawerBackground = Color(0xFF000000),
    sheetBackground = Color(0xFF1A1A1A),
    auroraStart = Color(0xFF1E3A98),
    auroraMid = Color(0xFF2A297A),
    auroraEnd = Color(0xFF171443),
    greetingGlow = Color(0x2E1E3A98),
    glassTint = Color(0xFF1A1A1A),
    glassTintStrong = Color(0xFF1C1C1C),
    glassHighlightTop = Color(0x00FFFFFF),
    glassHighlightBottom = Color(0x00FFFFFF),
    glassBorder = Color(0x00FFFFFF),
    glassShadow = Color(0x99000000),
    inlineCodeBackground = Color(0xFF1F1F1F),
    inlineCodeText = Color(0xFF9FBFFF),
    codeKeyword = Color(0xFFA78BFA),
    codeString = Color(0xFF6DD4A6),
    codeNumber = Color(0xFFF3BE72),
    codeComment = Color(0xFF6E788E),
    codeFunction = Color(0xFF7CB2FF),
    codeType = Color(0xFFE88CB5)
)

/** Kept for compatibility with any caller referencing legacy factories. */
internal fun lightPalette(@Suppress("UNUSED_PARAMETER") accent: Color): AtomindPalette =
    warmLightPalette()

internal fun darkPalette(@Suppress("UNUSED_PARAMETER") accent: Color, pureBlack: Boolean = false): AtomindPalette =
    warmDarkPalette(pureBlack)
