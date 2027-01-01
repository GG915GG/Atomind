package com.atomind.chat.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.LocalAtomClock
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.LocalDesignStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Google 4-color / Gemini starlight spectral stops.
 * Calibrated to stay vibrant, luminous, and jewel-clean on both OLED pure-black and icy light.
 */
private val GeminiBlue = Color(0xFF4285F4)
private val GeminiElectricBlue = Color(0xFF3B82F6)
private val GeminiViolet = Color(0xFF8B5CF6)
private val GeminiPurple = Color(0xFFA855F7)
private val GeminiRose = Color(0xFFEC4899)
private val GeminiRed = Color(0xFFEA4335)
private val GeminiGold = Color(0xFFFBBC05)
private val GeminiGreen = Color(0xFF34A853)

private val GeminiSweepStops = listOf(
    GeminiBlue,
    GeminiElectricBlue,
    GeminiViolet,
    GeminiPurple,
    GeminiRose,
    GeminiRed,
    GeminiGold,
    GeminiGreen,
    GeminiBlue
)

/**
 * Dual-style brand atom driven strictly from the draw phase via [LocalAtomClock]:
 * - Zero recomposition overhead at 120Hz (both hero and inline bubbles).
 * - Both styles anchor idle / initial electrons at the exact -42° orbit apogees:
 *   bottom-left (180°) and top-right (0°), matching ic_launcher_foreground.xml.
 * - WARM: crisp architectural orbits in warm ink/ivory with a luminous terracotta nucleus.
 * - AURORA: vivid Google 4-color / Gemini starlight spectrum orbits with rotating sweep light,
 *   soft layered chromatic depth, luminous diagonal twin electrons with tapered prismatic trails,
 *   and a sparkling 4-point Gemini jewel star core.
 */
@Composable
fun ThinkingAtomIcon(
    thinking: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    dotColor: Color = tint,
    nucleusColor: Color? = null,
    orbitGapColor: Color = Color.Transparent,
    hero: Boolean = false
) {
    val palette = LocalAtomindPalette.current
    val style = LocalDesignStyle.current
    val clock = LocalAtomClock.current
    val activeState = animateFloatAsState(
        targetValue = if (thinking) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = AtomindMotion.EmphasizedDecelerate),
        label = "atomActive"
    )
    val isAurora = style == DesignStyle.AURORA

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val active = activeState.value
        val isDark = palette.isDark
        // Read shared clock ONLY in draw phase — zero recomposition at 120Hz.
        // Idle / initial position anchors cleanly at 0° (top-right apogee) & 180° (bottom-left apogee)
        // on the -42° orbit, matching ic_launcher_foreground.xml exactly.
        val shouldAnimate = hero || thinking || active > 0.01f
        val baseAngle = if (shouldAnimate) clock?.orbitDegrees?.value ?: 0f else 0f
        val electronAngle = if (thinking) (baseAngle * 2.0f) % 360f else baseAngle

        val stroke = (w * if (hero) 0.056f else 0.072f).coerceAtLeast(1.15f)
        val outline = Stroke(width = stroke, cap = StrokeCap.Round)
        val rx = w * 0.44f
        val ry = h * 0.195f
        val tilt = 42f

        val coreColor = nucleusColor ?: if (isAurora) GeminiBlue else palette.accent

        if (isAurora) {
            // Vivid Google 4-color / Gemini ambient aura — airy & jewel-bright, never muddy.
            val haloAlpha = when {
                hero && isDark -> 0.24f + 0.14f * active
                hero -> 0.16f + 0.10f * active
                else -> (if (isDark) 0.22f else 0.14f) * active
            }
            if (haloAlpha > 0.01f) {
                val haloR = w * (if (hero) 0.54f else 0.48f)
                val phaseRad = (baseAngle * (PI / 180.0)).toFloat()
                val shiftX = cos(phaseRad) * w * 0.06f
                val shiftY = sin(phaseRad) * h * 0.06f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.00f to GeminiViolet.copy(alpha = haloAlpha * 0.90f),
                        0.38f to GeminiBlue.copy(alpha = haloAlpha * 0.55f),
                        0.68f to GeminiRose.copy(alpha = haloAlpha * 0.22f),
                        1.00f to Color.Transparent,
                        center = Offset(center.x + shiftX, center.y + shiftY),
                        radius = haloR
                    ),
                    radius = haloR,
                    center = Offset(center.x + shiftX, center.y + shiftY)
                )
            }

            // Rotating spectral sweep & linear brushes for continuous liquid-prism motion.
            val gradRad = (baseAngle * (PI / 180.0)).toFloat()
            val gx = cos(gradRad) * w * 0.48f
            val gy = sin(gradRad) * h * 0.48f

            // Back orbit (+42°): Google blue -> green -> gold -> violet spectrum loop.
            val backBrush = Brush.linearGradient(
                colors = if (isDark) {
                    listOf(GeminiElectricBlue, GeminiGreen, GeminiGold, GeminiRed, GeminiViolet, GeminiElectricBlue)
                } else {
                    listOf(Color(0xFF2563EB), Color(0xFF16A34A), Color(0xFFEAB308), Color(0xFFDC2626), Color(0xFF7C3AED), Color(0xFF2563EB))
                },
                start = Offset(center.x - gx, center.y - gy),
                end = Offset(center.x + gx, center.y + gy)
            )
            // Front orbit (-42°): primary Gemini signature sweep (blue -> violet -> rose -> gold -> green).
            val frontSweepColors = if (isDark) {
                GeminiSweepStops
            } else {
                listOf(
                    Color(0xFF2563EB),
                    Color(0xFF3B82F6),
                    Color(0xFF7C3AED),
                    Color(0xFF9333EA),
                    Color(0xFFDB2777),
                    Color(0xFFDC2626),
                    Color(0xFFD97706),
                    Color(0xFF16A34A),
                    Color(0xFF2563EB)
                )
            }
            // Rotating spectral sweep gradient anchored cleanly on the front ellipse
            val frontBrush = Brush.linearGradient(
                colors = frontSweepColors,
                start = Offset(center.x - gx, center.y - gy),
                end = Offset(center.x + gx, center.y + gy)
            )

            val backGlowStroke = Stroke(width = stroke * (if (hero) 2.6f else 2.2f), cap = StrokeCap.Round)
            val frontGlowStroke = Stroke(width = stroke * (if (hero) 3.0f else 2.4f), cap = StrokeCap.Round)
            val backCoreAlpha = (if (isDark) 0.78f else 0.76f) + 0.22f * active
            val frontCoreAlpha = (if (isDark) 0.94f else 0.92f) + 0.06f * active

            // Back orbit (+42°)
            rotate(degrees = tilt, pivot = center) {
                // Soft chromatic outer bloom (crisper in dark OLED, feather-light in light mode)
                drawOval(
                    brush = backBrush,
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = backGlowStroke,
                    alpha = (if (isDark) 0.16f else 0.10f) + 0.08f * active
                )
                drawOval(
                    brush = backBrush,
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = outline,
                    alpha = backCoreAlpha
                )
            }

            // Subtle 3D crossing separation behind front orbit for crisp woven depth.
            val gapColor = if (orbitGapColor != Color.Transparent) orbitGapColor else palette.background
            if (hero && gapColor != Color.Transparent) {
                rotate(degrees = -tilt, pivot = center) {
                    drawOval(
                        color = gapColor.copy(alpha = if (isDark) 0.65f else 0.78f),
                        topLeft = Offset(center.x - rx, center.y - ry),
                        size = Size(rx * 2f, ry * 2f),
                        style = Stroke(width = stroke * 1.95f, cap = StrokeCap.Round)
                    )
                }
            }

            // Front mirrored orbit (-42°) with live rotating sweep light
            rotate(degrees = -tilt, pivot = center) {
                drawOval(
                    brush = frontBrush,
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = frontGlowStroke,
                    alpha = (if (isDark) 0.22f else 0.12f) + 0.10f * active
                )
                drawOval(
                    brush = frontBrush,
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = outline,
                    alpha = frontCoreAlpha
                )
                // Crisp specular sheen travelling along the front ellipse
                val sheenBrush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = if (isDark) 0.55f else 0.48f),
                        Color.Transparent
                    ),
                    start = Offset(center.x - gx, center.y - gy),
                    end = Offset(center.x + gx, center.y + gy)
                )
                drawOval(
                    brush = sheenBrush,
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = stroke * 0.55f, cap = StrokeCap.Round),
                    alpha = 0.65f + 0.35f * active
                )
            }

            // Twin electrons on SEPARATE orbits (one on +42° back orbit, one on -42° front orbit),
            // starting symmetrically across the emblem with natural opposite-track motion.
            val eAlpha = if (hero) 0.94f + 0.06f * active else (0.72f + 0.28f * active)
            val electronR = stroke * (if (hero) 1.24f else 1.28f)
            val showTrail = hero || active > 0.04f
            // Electron 1 on front orbit (-42°): Google Blue -> Violet -> Rose prism
            drawAuroraElectron(
                center = center,
                rx = rx,
                ry = ry,
                orbitTilt = -tilt,
                angleDeg = electronAngle,
                stroke = stroke,
                electronRadius = electronR,
                headColor = if (isDark) Color(0xFF60A5FA) else GeminiBlue,
                midColor = GeminiPurple,
                tailColor = GeminiRose,
                gapColor = gapColor,
                alpha = eAlpha,
                trailStrength = if (showTrail) (if (hero) 0.85f else active) else 0f,
                isDark = isDark
            )
            // Electron 2 on back orbit (+42°): Google Gold -> Red -> Green prism
            drawAuroraElectron(
                center = center,
                rx = rx,
                ry = ry,
                orbitTilt = tilt,
                angleDeg = (electronAngle + 180f) % 360f,
                stroke = stroke,
                electronRadius = electronR,
                headColor = if (isDark) Color(0xFFFCD34D) else GeminiGold,
                midColor = GeminiRed,
                tailColor = GeminiGreen,
                gapColor = gapColor,
                alpha = eAlpha,
                trailStrength = if (showTrail) (if (hero) 0.85f else active) else 0f,
                isDark = isDark
            )

            // Luminous 4-point Gemini star jewel nucleus
            val starOuterR = w * (if (hero) 0.145f else 0.165f)
            drawGeminiStarNucleus(
                center = center,
                outerRadius = starOuterR,
                rotationDeg = (baseAngle * 0.25f) * active,
                gapColor = gapColor,
                hero = hero,
                isDark = isDark,
                active = active
            )
        } else {
            // WARM (Claude): quiet, architectural terracotta emblem unchanged in character.
            // Idle/initial twin electrons also sit symmetrically at -42° orbit 0° (top-right) & 180° (bottom-left).
            if (hero || active > 0.05f) {
                val haloAlpha = if (hero) 0.16f + 0.12f * active else 0.12f * active
                val haloRadius = w * (if (hero) 0.54f else 0.46f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            coreColor.copy(alpha = haloAlpha),
                            coreColor.copy(alpha = haloAlpha * 0.30f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = haloRadius
                    ),
                    radius = haloRadius,
                    center = center
                )
            }

            // Back orbit (+42°)
            rotate(degrees = tilt, pivot = center) {
                drawOval(
                    color = tint.copy(alpha = 0.80f + 0.20f * active),
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = outline
                )
            }

            // Front mirrored orbit (-42°)
            rotate(degrees = -tilt, pivot = center) {
                drawOval(
                    color = tint.copy(alpha = 0.90f + 0.10f * active),
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = outline
                )
            }

            // Twin electrons on SEPARATE orbits (+42° and -42°), opposite phase.
            val showElectrons = hero || active > 0.02f
            if (showElectrons) {
                val eAlpha = if (hero) 0.88f + 0.12f * active else active
                val electronR = stroke * (if (hero) 1.08f else 1.15f)
                drawWarmElectron(
                    center = center, rx = rx, ry = ry, orbitTilt = tilt,
                    angleDeg = electronAngle, stroke = stroke, electronRadius = electronR,
                    color = dotColor, gapColor = orbitGapColor, alpha = eAlpha
                )
                drawWarmElectron(
                    center = center, rx = rx, ry = ry, orbitTilt = -tilt,
                    angleDeg = (electronAngle + 180f) % 360f, stroke = stroke, electronRadius = electronR,
                    color = dotColor, gapColor = orbitGapColor, alpha = eAlpha
                )
            }

            // Clean terracotta nucleus dot
            val nucR = stroke * (if (hero) 1.35f else 1.18f)
            drawCircle(color = coreColor, radius = nucR, center = center)
            if (hero) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.28f),
                    radius = nucR * 0.36f,
                    center = Offset(center.x - nucR * 0.26f, center.y - nucR * 0.26f)
                )
            }
        }
    }
}

private fun orbitPoint(
    center: Offset,
    rx: Float,
    ry: Float,
    orbitTilt: Float,
    angleDeg: Float
): Offset {
    val tiltRad = orbitTilt * (PI / 180.0)
    val cosT = cos(tiltRad).toFloat()
    val sinT = sin(tiltRad).toFloat()
    val rad = angleDeg * (PI / 180.0)
    val x = (rx * cos(rad)).toFloat()
    val y = (ry * sin(rad)).toFloat()
    return Offset(
        center.x + (x * cosT - y * sinT),
        center.y + (x * sinT + y * cosT)
    )
}

private fun DrawScope.drawAuroraElectron(
    center: Offset,
    rx: Float,
    ry: Float,
    orbitTilt: Float,
    angleDeg: Float,
    stroke: Float,
    electronRadius: Float,
    headColor: Color,
    midColor: Color,
    tailColor: Color,
    gapColor: Color,
    alpha: Float,
    trailStrength: Float,
    isDark: Boolean
) {
    if (trailStrength > 0.02f) {
        val tailSteps = 14
        val arcSpan = 62f
        for (i in tailSteps downTo 1) {
            val t0 = i.toFloat() / tailSteps
            val t1 = (i - 1).toFloat() / tailSteps
            val p0 = orbitPoint(center, rx, ry, orbitTilt, angleDeg - arcSpan * t0)
            val p1 = orbitPoint(center, rx, ry, orbitTilt, angleDeg - arcSpan * t1)
            val fade = 1f - t0
            val segColor = if (t0 < 0.45f) {
                lerp(headColor, midColor, t0 / 0.45f)
            } else {
                lerp(midColor, tailColor, (t0 - 0.45f) / 0.55f)
            }
            val segAlpha = alpha * trailStrength * fade * fade * if (isDark) 0.85f else 0.72f
            val segWidth = stroke * (0.38f + 1.05f * fade)
            drawLine(
                color = segColor.copy(alpha = segAlpha),
                start = p0,
                end = p1,
                strokeWidth = segWidth,
                cap = StrokeCap.Round
            )
        }
    }

    val head = orbitPoint(center, rx, ry, orbitTilt, angleDeg)
    if (gapColor != Color.Transparent) {
        drawCircle(gapColor.copy(alpha = alpha * 0.86f), electronRadius + stroke * 0.42f, head)
    }
    // Soft prismatic bloom + crisp saturated rim + luminous white-hot center
    drawCircle(
        brush = Brush.radialGradient(
            0.00f to headColor.copy(alpha = alpha * if (isDark) 0.62f else 0.42f),
            0.48f to midColor.copy(alpha = alpha * if (isDark) 0.30f else 0.18f),
            1.00f to Color.Transparent,
            center = head,
            radius = electronRadius * 2.55f
        ),
        radius = electronRadius * 2.55f,
        center = head
    )
    drawCircle(color = headColor.copy(alpha = alpha), radius = electronRadius, center = head)
    drawCircle(color = Color.White.copy(alpha = alpha * if (isDark) 0.94f else 0.82f), radius = electronRadius * 0.46f, center = head)
}

private fun DrawScope.drawGeminiStarNucleus(
    center: Offset,
    outerRadius: Float,
    rotationDeg: Float,
    gapColor: Color,
    hero: Boolean,
    isDark: Boolean,
    active: Float
) {
    val innerRatio = 0.28f
    val inner = outerRadius * innerRatio
    val starPath = Path().apply {
        moveTo(center.x, center.y - outerRadius)
        quadraticTo(center.x + inner * 0.42f, center.y - inner * 0.42f, center.x + outerRadius, center.y)
        quadraticTo(center.x + inner * 0.42f, center.y + inner * 0.42f, center.x, center.y + outerRadius)
        quadraticTo(center.x - inner * 0.42f, center.y + inner * 0.42f, center.x - outerRadius, center.y)
        quadraticTo(center.x - inner * 0.42f, center.y - inner * 0.42f, center.x, center.y - outerRadius)
        close()
    }

    rotate(degrees = rotationDeg, pivot = center) {
        // Soft star glow
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to Color.White.copy(alpha = if (isDark) 0.34f + 0.14f * active else 0.28f),
                0.45f to GeminiViolet.copy(alpha = if (isDark) 0.26f + 0.12f * active else 0.18f),
                1.00f to Color.Transparent,
                center = center,
                radius = outerRadius * 1.9f
            ),
            radius = outerRadius * 1.9f,
            center = center
        )
        // Clean cutout cushion so the star separates crisply from the crossing orbits
        if (gapColor != Color.Transparent) {
            drawPath(
                path = starPath,
                color = gapColor.copy(alpha = if (isDark) 0.90f else 0.94f),
                style = Stroke(width = (outerRadius * 0.30f).coerceAtLeast(1.8f), join = StrokeJoin.Round)
            )
        }
        // Vivid diagonal Gemini star fill (blue -> violet -> rose -> gold)
        val starBrush = Brush.linearGradient(
            colors = listOf(
                GeminiBlue,
                GeminiPurple,
                GeminiRose,
                GeminiGold
            ),
            start = Offset(center.x - outerRadius * 0.9f, center.y - outerRadius * 0.9f),
            end = Offset(center.x + outerRadius * 0.9f, center.y + outerRadius * 0.9f)
        )
        drawPath(path = starPath, brush = starBrush)
        // Delicate specular core highlight for jewel sparkle
        drawCircle(
            color = Color.White.copy(alpha = if (hero) 0.90f else 0.80f),
            radius = outerRadius * (if (hero) 0.20f else 0.24f),
            center = center
        )
    }
}

private fun DrawScope.drawWarmElectron(
    center: Offset,
    rx: Float,
    ry: Float,
    orbitTilt: Float,
    angleDeg: Float,
    stroke: Float,
    electronRadius: Float,
    color: Color,
    gapColor: Color,
    alpha: Float
) {
    val tailSteps = 12
    val arcSpan = 56f
    for (i in tailSteps downTo 1) {
        val t0 = i.toFloat() / tailSteps
        val t1 = (i - 1).toFloat() / tailSteps
        val p0 = orbitPoint(center, rx, ry, orbitTilt, angleDeg - arcSpan * t0)
        val p1 = orbitPoint(center, rx, ry, orbitTilt, angleDeg - arcSpan * t1)
        val fade = 1f - t0
        val segAlpha = alpha * fade * fade * 0.50f
        val segWidth = stroke * (0.35f + 0.85f * fade)
        drawLine(
            color = color.copy(alpha = segAlpha),
            start = p0,
            end = p1,
            strokeWidth = segWidth,
            cap = StrokeCap.Round
        )
    }

    val head = orbitPoint(center, rx, ry, orbitTilt, angleDeg)
    if (gapColor != Color.Transparent) {
        drawCircle(gapColor.copy(alpha = alpha * 0.75f), electronRadius + stroke * 0.45f, head)
    }
    drawCircle(color.copy(alpha = alpha * 0.25f), electronRadius * 2.15f, head)
    drawCircle(color.copy(alpha = alpha), electronRadius, head)
    drawCircle(Color.White.copy(alpha = alpha * 0.45f), electronRadius * 0.45f, head)
}

/** Chunky, short, round-capped send arrow. */
@Composable
fun SendArrowIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    strokeFraction: Float = 0.14f,
    headFraction: Float = 0.24f,
    topFraction: Float = 0.19f,
    bottomFraction: Float = 0.82f
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * strokeFraction
        val cx = w / 2f
        val top = h * topFraction
        val bottom = h * bottomFraction
        val head = w * headFraction
        val path = Path().apply {
            moveTo(cx, bottom)
            lineTo(cx, top)
            moveTo(cx - head, top + head)
            lineTo(cx, top)
            lineTo(cx + head, top + head)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** Minimal rounded square + pencil compose glyph (Claude-style new chat icon). */
@Composable
fun NewChatIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val stroke = w * 0.082f
        val pad = w * 0.15f
        val right = w * 0.84f
        val bottom = w * 0.85f
        val boxR = w * 0.18f
        val path = Path().apply {
            moveTo(w * 0.56f, pad)
            lineTo(pad + boxR, pad)
            quadraticTo(pad, pad, pad, pad + boxR)
            lineTo(pad, bottom - boxR)
            quadraticTo(pad, bottom, pad + boxR, bottom)
            lineTo(right - boxR, bottom)
            quadraticTo(right, bottom, right, bottom - boxR)
            lineTo(right, w * 0.44f)
        }
        drawPath(path, color = tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(
            color = tint,
            start = Offset(w * 0.44f, w * 0.56f),
            end = Offset(w * 0.86f, w * 0.14f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/** Two-line staggered minimalist menu glyph (matching Claude/Gemini top-left icon). */
@Composable
fun MenuLinesIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (h * 0.095f).coerceAtLeast(1.6f)
        val xStart = w * 0.16f
        drawLine(tint, Offset(xStart, h * 0.36f), Offset(w * 0.84f, h * 0.36f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(xStart, h * 0.64f), Offset(w * 0.62f, h * 0.64f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** Compact chat glyph used inside model picker pill. */
@Composable
fun ModelsGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = s * 0.10f
        val left = s * 0.06f
        val top = s * 0.10f
        val boxW = s * 0.86f
        val boxH = s * 0.72f
        val radius = s * 0.20f
        drawRoundRect(
            color = tint,
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val lineStart = left + s * 0.16f
        val lineEnd = left + s * 0.60f
        listOf(top + boxH * 0.34f, top + boxH * 0.66f).forEach { y ->
            drawLine(tint, Offset(lineStart, y), Offset(lineEnd, y), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        drawCircle(tint, radius = s * 0.17f, center = Offset(left + boxW * 0.86f, top + boxH * 0.98f))
    }
}
