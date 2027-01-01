package com.atomind.chat.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * G2 continuous-curvature rounded rectangle (Apple-style squircle / continuous corners).
 *
 * Standard RoundedCornerShape joins a straight line (curvature = 0) directly to a circular arc
 * (curvature = 1/R), causing a visible tangent/curvature 'pinch' — especially glaring under
 * liquid-glass refraction. This shape uses Figma / Apple-style corner smoothing:
 * each corner consists of an entry cubic clothoid blend, a central circular arc, and an exit
 * cubic clothoid blend, yielding smooth curvature acceleration into every edge.
 *
 * @param topStart / topEnd / bottomEnd / bottomStart Corner radius.
 * @param smoothing 0f = circular arc (M3 default), 0.6f = Apple iOS / modern Google smooth corner,
 *                  1.0f = maximally soft superellipse-like corner.
 */
@Immutable
class SquircleShape(
    private val topStart: Dp,
    private val topEnd: Dp = topStart,
    private val bottomEnd: Dp = topStart,
    private val bottomStart: Dp = topStart,
    val smoothing: Float = DEFAULT_SMOOTHING
) : Shape {

    constructor(radius: Dp, smoothing: Float = DEFAULT_SMOOTHING) :
        this(radius, radius, radius, radius, smoothing)

    // Tiny thread-safe MRU cache so shared instances like SquircleShape.Capsule stay alloc-free
    // across multiple buttons/pills of different sizes drawn in the same frame.
    private val cacheLock = Any()
    private val cacheEntries = arrayOfNulls<CacheEntry>(CACHE_CAPACITY)
    private var nextSlot = 0

    private class CacheEntry(val key: CacheKey, val path: Path)

    private data class CacheKey(
        val width: Float,
        val height: Float,
        val tl: Float,
        val tr: Float,
        val br: Float,
        val bl: Float,
        val smoothing: Float
    )

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || !w.isFinite() || !h.isFinite()) {
            return Outline.Rectangle(Rect(Offset.Zero, Size(max(w, 0f), max(h, 0f))))
        }

        val s = smoothing.coerceIn(0f, 1f)
        val rawTl = with(density) { (if (layoutDirection == LayoutDirection.Ltr) topStart else topEnd).toPx() }
        val rawTr = with(density) { (if (layoutDirection == LayoutDirection.Ltr) topEnd else topStart).toPx() }
        val rawBr = with(density) { (if (layoutDirection == LayoutDirection.Ltr) bottomEnd else bottomStart).toPx() }
        val rawBl = with(density) { (if (layoutDirection == LayoutDirection.Ltr) bottomStart else bottomEnd).toPx() }

        val tl = max(0f, rawTl)
        val tr = max(0f, rawTr)
        val br = max(0f, rawBr)
        val bl = max(0f, rawBl)

        if (tl <= EPS && tr <= EPS && br <= EPS && bl <= EPS) {
            return Outline.Rectangle(Rect(Offset.Zero, size))
        }

        val key = CacheKey(w, h, tl, tr, br, bl, s)
        synchronized(cacheLock) {
            for (entry in cacheEntries) {
                if (entry != null && entry.key == key) {
                    return Outline.Generic(entry.path)
                }
            }
        }

        val path = buildSquirclePath(w, h, tl, tr, br, bl, s)
        synchronized(cacheLock) {
            // Re-check in case another thread populated the same key meanwhile.
            for (entry in cacheEntries) {
                if (entry != null && entry.key == key) {
                    return Outline.Generic(entry.path)
                }
            }
            cacheEntries[nextSlot] = CacheEntry(key, path)
            nextSlot = (nextSlot + 1) % CACHE_CAPACITY
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SquircleShape) return false
        return topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart &&
            smoothing == other.smoothing
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        result = 31 * result + smoothing.hashCode()
        return result
    }

    companion object {
        const val DEFAULT_SMOOTHING = 0.6f
        val Capsule = SquircleShape(9999.dp, smoothing = 0.6f)
        private const val EPS = 0.01f
        private const val CACHE_CAPACITY = 4
    }
}

private const val DEG_TO_RAD = (PI / 180.0).toFloat()
private val SQRT_2 = sqrt(2f)

private class SquircleCornerParams(
    val r: Float,
    val p: Float,
    val effectiveS: Float,
    val a: Float,
    val b: Float,
    val c: Float,
    val d: Float
)

private val ZERO_CORNER = SquircleCornerParams(0f, 0f, 0f, 0f, 0f, 0f, 0f)

private fun computeCornerParams(radius: Float, budget: Float, smoothing: Float): SquircleCornerParams {
    if (radius <= 0.01f || budget <= 0.01f) return ZERO_CORNER
    val r = min(radius, budget)
    // Clamp p to the corner's guaranteed edge share so adjacent corners never cross.
    val p = min((1f + smoothing) * r, budget)
    val effectiveS = ((p / r) - 1f).coerceIn(0f, 1f)
    if (effectiveS <= 0.001f) {
        return SquircleCornerParams(r = r, p = r, effectiveS = 0f, a = 0f, b = 0f, c = 0f, d = 0f)
    }
    val angleAlpha = 45f * effectiveS
    val angleBeta = 90f * (1f - effectiveS)
    val alphaRad = angleAlpha * DEG_TO_RAD
    val betaRad = angleBeta * DEG_TO_RAD
    val arcSectionLength = sin(betaRad * 0.5f) * r * SQRT_2
    val c = r * tan(alphaRad * 0.5f) * cos(alphaRad)
    val d = c * tan(alphaRad)
    // Guard against tiny FP overshoot so cubic handles never invert.
    val b = max(0f, (p - arcSectionLength - c - d) / 3f)
    val a = 2f * b
    return SquircleCornerParams(r = r, p = p, effectiveS = effectiveS, a = a, b = b, c = c, d = d)
}

private fun edgeBudget(size: Float, selfRadius: Float, neighborRadius: Float): Float {
    if (selfRadius <= 0.01f) return 0f
    val sum = selfRadius + max(0f, neighborRadius)
    return if (sum > 0.01f) size * (selfRadius / sum) else size * 0.5f
}

/**
 * Pure continuous-corner path builder matching Figma's published smooth-corner geometry.
 * Uses CSS-proportional edge scaling so symmetric rectangles, capsules, bottom sheets, and
 * asymmetric chat bubbles are all strictly seamless, clockwise, and self-intersection-free.
 * Runs in O(1) using only elementary trig — safe to call inside Compose layout / draw passes.
 */
fun buildSquirclePath(
    width: Float,
    height: Float,
    topLeft: Float,
    topRight: Float,
    bottomRight: Float,
    bottomLeft: Float,
    smoothing: Float = SquircleShape.DEFAULT_SMOOTHING
): Path {
    val path = Path()
    if (width <= 0f || height <= 0f || !width.isFinite() || !height.isFinite()) return path
    val s = smoothing.coerceIn(0f, 1f)

    var rTl = max(0f, topLeft)
    var rTr = max(0f, topRight)
    var rBr = max(0f, bottomRight)
    var rBl = max(0f, bottomLeft)

    // CSS border-radius proportional scale factor prevents overlapping radii on any edge.
    var k = 1f
    if (rTl + rTr > width) k = min(k, width / (rTl + rTr))
    if (rBl + rBr > width) k = min(k, width / (rBl + rBr))
    if (rTl + rBl > height) k = min(k, height / (rTl + rBl))
    if (rTr + rBr > height) k = min(k, height / (rTr + rBr))
    if (k < 1f) {
        rTl *= k
        rTr *= k
        rBr *= k
        rBl *= k
    }

    // Each corner gets its proportional share along both adjacent edges so smooth tails (p)
    // never collide even for asymmetric shapes such as bottom sheets or message bubbles.
    val tl = computeCornerParams(rTl, min(edgeBudget(width, rTl, rTr), edgeBudget(height, rTl, rBl)), s)
    val tr = computeCornerParams(rTr, min(edgeBudget(width, rTr, rTl), edgeBudget(height, rTr, rBr)), s)
    val br = computeCornerParams(rBr, min(edgeBudget(width, rBr, rBl), edgeBudget(height, rBr, rTr)), s)
    val bl = computeCornerParams(rBl, min(edgeBudget(width, rBl, rBr), edgeBudget(height, rBl, rTl)), s)

    // Start on top edge just before top-right corner (clockwise winding).
    path.moveTo(width - tr.p, 0f)

    // --- Top-Right corner ---
    if (tr.r > 0.01f) {
        val rect = Rect(width - 2f * tr.r, 0f, width, 2f * tr.r)
        if (tr.effectiveS <= 0.001f) {
            path.arcTo(rect, -90f, 90f, false)
        } else {
            val sweep = 90f * (1f - tr.effectiveS)
            val startAngle = -90f + 45f * tr.effectiveS
            path.cubicTo(
                width - tr.p + tr.a, 0f,
                width - tr.p + tr.a + tr.b, 0f,
                width - tr.p + tr.a + tr.b + tr.c, tr.d
            )
            if (sweep > 0.01f) {
                path.arcTo(rect, startAngle, sweep, false)
            }
            path.cubicTo(
                width, tr.p - tr.a - tr.b,
                width, tr.p - tr.a,
                width, tr.p
            )
        }
    } else {
        path.lineTo(width, 0f)
    }

    // --- Right edge & Bottom-Right corner ---
    path.lineTo(width, height - br.p)
    if (br.r > 0.01f) {
        val rect = Rect(width - 2f * br.r, height - 2f * br.r, width, height)
        if (br.effectiveS <= 0.001f) {
            path.arcTo(rect, 0f, 90f, false)
        } else {
            val sweep = 90f * (1f - br.effectiveS)
            val startAngle = 0f + 45f * br.effectiveS
            path.cubicTo(
                width, height - br.p + br.a,
                width, height - br.p + br.a + br.b,
                width - br.d, height - br.p + br.a + br.b + br.c
            )
            if (sweep > 0.01f) {
                path.arcTo(rect, startAngle, sweep, false)
            }
            path.cubicTo(
                width - br.p + br.a + br.b, height,
                width - br.p + br.a, height,
                width - br.p, height
            )
        }
    } else {
        path.lineTo(width, height)
    }

    // --- Bottom edge & Bottom-Left corner ---
    path.lineTo(bl.p, height)
    if (bl.r > 0.01f) {
        val rect = Rect(0f, height - 2f * bl.r, 2f * bl.r, height)
        if (bl.effectiveS <= 0.001f) {
            path.arcTo(rect, 90f, 90f, false)
        } else {
            val sweep = 90f * (1f - bl.effectiveS)
            val startAngle = 90f + 45f * bl.effectiveS
            path.cubicTo(
                bl.p - bl.a, height,
                bl.p - bl.a - bl.b, height,
                bl.p - bl.a - bl.b - bl.c, height - bl.d
            )
            if (sweep > 0.01f) {
                path.arcTo(rect, startAngle, sweep, false)
            }
            path.cubicTo(
                0f, height - bl.p + bl.a + bl.b,
                0f, height - bl.p + bl.a,
                0f, height - bl.p
            )
        }
    } else {
        path.lineTo(0f, height)
    }

    // --- Left edge & Top-Left corner ---
    path.lineTo(0f, tl.p)
    if (tl.r > 0.01f) {
        val rect = Rect(0f, 0f, 2f * tl.r, 2f * tl.r)
        if (tl.effectiveS <= 0.001f) {
            path.arcTo(rect, 180f, 90f, false)
        } else {
            val sweep = 90f * (1f - tl.effectiveS)
            val startAngle = 180f + 45f * tl.effectiveS
            path.cubicTo(
                0f, tl.p - tl.a,
                0f, tl.p - tl.a - tl.b,
                tl.d, tl.p - tl.a - tl.b - tl.c
            )
            if (sweep > 0.01f) {
                path.arcTo(rect, startAngle, sweep, false)
            }
            path.cubicTo(
                tl.p - tl.a - tl.b, 0f,
                tl.p - tl.a, 0f,
                tl.p, 0f
            )
        }
    } else {
        path.lineTo(0f, 0f)
    }

    path.close()
    return path
}