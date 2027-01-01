package com.atomind.chat.ui.design

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Optical parameters for a Liquid Glass surface.
 */
@Immutable
data class GlassStyle(
    val tint: Color,
    val blurRadiusDp: Float = 14f,
    val refractionDp: Float = 12f,
    val dispersion: Float = 0.34f,
    val bevelWidthDp: Float = 18f,
    val highlightTopColor: Color,
    val highlightBottomColor: Color,
    val borderColor: Color,
    /** Hairline rim stroke width in dp. Composer uses 0.57dp (~2px @ 3.5x); pills keep 0.85dp. */
    val borderWidthDp: Float = 0.85f,
    /** When false the rim is drawn in flat [borderColor] (no top/bottom specular gradient). */
    val rimGradient: Boolean = true,
    val shadowColor: Color = Color(0x22000000),
    val shadowElevationDp: Float = 8f
)

/**
 * Holds a recorded screen-level backdrop GraphicsLayer so sibling floating chrome
 * (composer, scroll-to-bottom button, top pills, floating menus) can sample, blur,
 * and refract pixels behind them WITHOUT recursion.
 *
 * IMPORTANT: Glass surfaces must be siblings of the [glassBackdropSource] content,
 * never descendants of it.
 */
class GlassBackdropState internal constructor(val layer: GraphicsLayer) {
    var originInRoot by mutableStateOf(Offset.Unspecified)
    var sizePx by mutableStateOf(IntSize.Zero)

    // Plain volatile flag avoids triggering per-frame Snapshot writes during drawWithContent.
    @Volatile
    var hasRecorded: Boolean = false

    // Guard prevents accidental recursive recording if a glass surface is misplaced inside source.
    @Volatile
    internal var isRecording: Boolean = false

    // One-shot Compose signal flipped strictly once (false -> true) after the initial record so
    // sibling glass surfaces switch immediately from fallback to live refraction on frame 2.
    internal var firstFrameReady by mutableStateOf(false)
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdropState?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdropState(layer) }
}

/**
 * Records the subtree into [state] for sibling liquid-glass surfaces to sample.
 * Uses an explicit IntSize matching the source node and avoids per-frame state writes.
 */
fun Modifier.glassBackdropSource(state: GlassBackdropState): Modifier = this
    .onGloballyPositioned { coords ->
        val pos = coords.positionInRoot()
        if (state.originInRoot != pos) state.originInRoot = pos
        val sz = coords.size
        if (state.sizePx != sz) state.sizePx = sz
    }
    .drawWithContent {
        if (state.isRecording) {
            drawContent()
            return@drawWithContent
        }
        val recSize = IntSize(
            width = ceil(size.width).toInt().coerceAtLeast(1),
            height = ceil(size.height).toInt().coerceAtLeast(1)
        )
        state.isRecording = true
        try {
            state.layer.record(size = recSize) {
                this@drawWithContent.drawContent()
            }
            if (!state.hasRecorded) {
                state.hasRecorded = true
                state.firstFrameReady = true
            }
        } finally {
            state.isRecording = false
        }
        // Render the main canvas directly so asynchronous GraphicsLayer playback
        // cannot drop/ghost the entire transcript during rapid LazyColumn scroll.
        drawContent()
    }

/**
 * Convenience container that separates the backdrop source (background + transcript)
 * from sibling liquid-glass overlays.
 */
@Composable
fun GlassBackdropHost(
    modifier: Modifier = Modifier,
    backdrop: @Composable () -> Unit,
    overlays: @Composable BoxScope.() -> Unit
) {
    val state = rememberGlassBackdrop()
    CompositionLocalProvider(LocalGlassBackdrop provides state) {
        Box(modifier = modifier) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassBackdropSource(state)
            ) {
                backdrop()
            }
            overlays()
        }
    }
}

/**
 * Default liquid-glass styles tuned to match the translucent iOS 26 / flagship reference video:
 * blurred text & colorful source icons remain softly recognizable underneath and bend gracefully
 * along the curved bevel lip without harsh white borders or muddy gray haze.
 */
@Composable
fun defaultComposerGlassStyle(): GlassStyle {
    val p = LocalAtomindPalette.current
    return remember(p) {
        // Slightly denser glaze on the composer than generic glass pills so text beneath reads cleanly.
        val composerTint = if (p.isDark) p.glassTint.copy(alpha = 0.86f) else p.glassTint.copy(alpha = 0.94f)
        GlassStyle(
            tint = composerTint,
            blurRadiusDp = if (p.isDark) 4.0f else 3.5f,
            refractionDp = 0.45f,
            dispersion = 0f,
            bevelWidthDp = 2.5f,
            // Composer has no top/bottom sheen highlights: only a restrained neutral hairline.
            highlightTopColor = Color.Transparent,
            highlightBottomColor = Color.Transparent,
            // Composer rim: a single crisp neutral hairline (0.57dp = 2px @ 3.5x density),
            // never an orange/aurora accent glow. Dark uses translucent white; light uses the
            // warm neutral border token so the edge reads cleanly on the paper canvas.
            borderColor = if (p.isDark) Color.White.copy(alpha = 0.16f) else p.border,
            borderWidthDp = 0.85f,
            rimGradient = false,
            shadowColor = Color.Black.copy(alpha = if (p.isDark) 0.65f else 0.16f),
            shadowElevationDp = if (p.isDark) 16f else 12f
        )
    }
}

@Composable
fun defaultPillGlassStyle(strong: Boolean = false): GlassStyle {
    val p = LocalAtomindPalette.current
    return remember(p, strong) {
        GlassStyle(
            tint = if (strong) p.glassTintStrong else p.glassTint,
            blurRadiusDp = if (strong) 8.0f else 4.5f,
            refractionDp = if (strong) 8.0f else 7.5f,
            dispersion = if (p.isDark) 0.09f else 0.06f,
            bevelWidthDp = 8.0f,
            highlightTopColor = p.glassHighlightTop,
            highlightBottomColor = p.glassHighlightBottom,
            borderColor = p.glassBorder,
            borderWidthDp = 0.85f,
            shadowColor = p.glassShadow,
            shadowElevationDp = if (strong) 6f else 2f
        )
    }
}

/**
 * AGSL shader for continuous-curvature Liquid Glass optics (API 33+).
 * - Samples from a bleed-padded blurred backdrop (layerSize = glassSize + 2*glassOrigin) so
 *   text and colored icons approaching the edge bend smoothly INTO the rim with zero clamp smear.
 * - Scale-invariant superellipse SDF avoids pow(0, p) NaN on Adreno/Mali GPUs.
 * - Convex meniscus refraction curve stays calm over the center and bends sharply near the lip.
 * - Subtle rim-weighted chromatic dispersion + restrained Fresnel sheen, strictly premultiplied.
 */
private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 layerSize;
uniform float2 glassOrigin;
uniform float2 glassSize;
uniform float cornerRadius;
uniform float cornerExponent;
uniform float bevelWidth;
uniform float refractionStrength;
uniform float dispersion;
uniform float isDark;

float sdSquircle(float2 p, float2 b, float r, float expVal) {
    float2 q = abs(p) - b + float2(r);
    float2 m = max(q, float2(0.0));
    float mMax = max(m.x, m.y);
    float corner = 0.0;
    if (mMax > 0.0) {
        // Scale-invariant p-norm strictly avoids pow(0.0, y) NaN and overflow on mobile GPUs.
        float2 mn = m / mMax;
        float kx = (mn.x > 0.0) ? pow(mn.x, expVal) : 0.0;
        float ky = (mn.y > 0.0) ? pow(mn.y, expVal) : 0.0;
        corner = mMax * pow(max(kx + ky, 0.000001), 1.0 / expVal);
    }
    return corner + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 safeLayer = max(layerSize, float2(2.0));
    float2 safeGlass = max(glassSize, float2(2.0));
    float2 halfSize = safeGlass * 0.5;
    float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float expVal = clamp(cornerExponent, 2.0, 3.8);
    float2 localCoord = fragCoord - glassOrigin;
    float2 p = localCoord - halfSize;
    float d = sdSquircle(p, halfSize, r, expVal);

    // Outward normal via central finite difference, smoothly faded at any medial axis
    // so thin capsules and small circular buttons never flip or flicker at their center.
    float eps = 1.5;
    float nx = sdSquircle(p + float2(eps, 0.0), halfSize, r, expVal) - sdSquircle(p - float2(eps, 0.0), halfSize, r, expVal);
    float ny = sdSquircle(p + float2(0.0, eps), halfSize, r, expVal) - sdSquircle(p - float2(0.0, eps), halfSize, r, expVal);
    float2 grad = float2(nx, ny);
    float rawLen = length(grad);
    float2 n = (rawLen > 0.001) ? (grad / rawLen) : float2(0.0);
    n *= smoothstep(0.0, eps * 1.35, rawLen);

    // Inside depth measured from the outer glass contour.
    float depth = max(-d, 0.0);
    float bw = max(bevelWidth, 2.0);
    float t = clamp(1.0 - depth / bw, 0.0, 1.0);

    // Flat architectural glass sheet with a narrow, true curved bevel ONLY at the outer lip:
    // the interior stays optically flat & undistorted (never an inflated bubble).
    float lensCurve = pow(t, 3.6);

    float2 minCoord = float2(0.5);
    float2 maxCoord = safeLayer - float2(0.5);
    float2 refractOffset = -n * (refractionStrength * lensCurve);
    float2 baseCoord = clamp(fragCoord + refractOffset, minCoord, maxCoord);

    half4 cG = content.eval(baseCoord);
    half3 color;
    half outA;
    float disp = clamp(dispersion * lensCurve * t * 1.8, 0.0, 1.8);
    if (disp > 0.06) {
        float2 rCoord = clamp(baseCoord - n * disp, minCoord, maxCoord);
        float2 bCoord = clamp(baseCoord + n * disp, minCoord, maxCoord);
        half4 cR = content.eval(rCoord);
        half4 cB = content.eval(bCoord);
        color = half3(cR.r, cG.g, cB.b);
        outA = max(cG.a, max(cR.a, cB.a));
    } else {
        color = cG.rgb;
        outA = cG.a;
    }

    // Subtle optical vibrancy keeps refracted favicons & text crisp behind flat glass.
    half luma = dot(color, half3(0.2126, 0.7152, 0.0722));
    color = mix(half3(luma), color, mix(1.04, 1.06, isDark));

    // Crisp, hairline outer-edge grazing reflection only (no pillowy domed highlight).
    float2 lightDir = normalize(float2(-0.30, -0.95));
    float keySpec = max(dot(n, lightDir), 0.0);
    float backSpec = max(dot(n, -lightDir), 0.0) * 0.25;
    float rimBand = smoothstep(2.2, 0.0, depth);
    float sheen = (keySpec * 0.65 + backSpec) * rimBand;

    // Near-zero interior lift so the flat glass panel sits flush with the #181818 charcoal sheet.
    float lift = mix(0.012, 0.018, isDark) * lensCurve;
    float optBoost = lift + sheen * mix(0.09, 0.07, isDark);
    color += half3(optBoost) * outA;

    // Strict premultiplied-alpha output invariant: rgb in [0, outA].
    return half4(clamp(color, half3(0.0), half3(outA)), outA);
}
"""

private data class GlassEffectKey(
    val layerW: Int,
    val layerH: Int,
    val padPx: Int,
    val glassW: Float,
    val glassH: Float,
    val cornerPx: Float,
    val cornerExp: Float,
    val blurSigma: Float,
    val refractionPx: Float,
    val bevelPx: Float,
    val dispersion: Float,
    val isDark: Boolean,
    val useShader: Boolean
)

/**
 * Non-state cache held via remember {} so updating cached RenderEffect/RuntimeShader inside
 * drawWithContent never allocates per frame and never triggers redundant Compose invalidations.
 */
private class GlassEffectCache {
    var shader: RuntimeShader? = null
    var shaderBroken: Boolean = false
    var lastKey: GlassEffectKey? = null
    var lastEffect: ComposeRenderEffect? = null
    var reusableClipPath: Path? = null

    @RequiresApi(Build.VERSION_CODES.S)
    fun getOrCreate(
        layerW: Int,
        layerH: Int,
        padPx: Int,
        glassW: Float,
        glassH: Float,
        cornerPx: Float,
        cornerExp: Float,
        blurSigma: Float,
        refractionPx: Float,
        bevelPx: Float,
        dispersion: Float,
        isDark: Boolean
    ): ComposeRenderEffect? {
        val canUseShader = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !shaderBroken &&
            (refractionPx > 0.05f || dispersion > 0.005f)
        val key = GlassEffectKey(
            layerW = layerW,
            layerH = layerH,
            padPx = padPx,
            glassW = glassW,
            glassH = glassH,
            cornerPx = cornerPx,
            cornerExp = cornerExp,
            blurSigma = blurSigma,
            refractionPx = if (canUseShader) refractionPx else 0f,
            bevelPx = bevelPx,
            dispersion = if (canUseShader) dispersion else 0f,
            isDark = isDark,
            useShader = canUseShader
        )
        if (key == lastKey) return lastEffect

        val built = buildAndroidRenderEffect(
            layerW = layerW,
            layerH = layerH,
            padPx = padPx,
            glassW = glassW,
            glassH = glassH,
            cornerPx = cornerPx,
            cornerExp = cornerExp,
            blurSigma = blurSigma,
            refractionPx = refractionPx,
            bevelPx = bevelPx,
            dispersion = dispersion,
            isDark = isDark,
            canUseShader = canUseShader
        )?.asComposeRenderEffect()
        lastKey = key
        lastEffect = built
        return built
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildAndroidRenderEffect(
        layerW: Int,
        layerH: Int,
        padPx: Int,
        glassW: Float,
        glassH: Float,
        cornerPx: Float,
        cornerExp: Float,
        blurSigma: Float,
        refractionPx: Float,
        bevelPx: Float,
        dispersion: Float,
        isDark: Boolean,
        canUseShader: Boolean
    ): AndroidRenderEffect? {
        val blurEffect = if (blurSigma >= 0.5f) {
            val safeSigma = blurSigma.coerceIn(0.5f, 48f)
            AndroidRenderEffect.createBlurEffect(safeSigma, safeSigma, Shader.TileMode.CLAMP)
        } else {
            null
        }
        if (!canUseShader || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return blurEffect
        }
        return try {
            val rt = shader ?: RuntimeShader(LIQUID_GLASS_AGSL).also { shader = it }
            rt.setFloatUniform("layerSize", layerW.toFloat().coerceAtLeast(2f), layerH.toFloat().coerceAtLeast(2f))
            rt.setFloatUniform("glassOrigin", padPx.toFloat(), padPx.toFloat())
            rt.setFloatUniform("glassSize", glassW.coerceAtLeast(2f), glassH.coerceAtLeast(2f))
            rt.setFloatUniform("cornerRadius", cornerPx.coerceAtLeast(1f))
            rt.setFloatUniform("cornerExponent", cornerExp.coerceIn(2f, 3.8f))
            rt.setFloatUniform("bevelWidth", bevelPx.coerceAtLeast(2f))
            rt.setFloatUniform("refractionStrength", refractionPx.coerceAtLeast(0f))
            rt.setFloatUniform("dispersion", dispersion.coerceIn(0f, 1.5f))
            rt.setFloatUniform("isDark", if (isDark) 1f else 0f)
            val refraction = AndroidRenderEffect.createRuntimeShaderEffect(rt, "content")
            // createChainEffect(outer, inner): blur runs FIRST, feeding blurred pixels into refraction's 'content'.
            if (blurEffect != null) {
                AndroidRenderEffect.createChainEffect(refraction, blurEffect)
            } else {
                refraction
            }
        } catch (_: Throwable) {
            // OEM or software GPUs that reject AGSL gracefully keep pure backdrop blur.
            shader = null
            shaderBroken = true
            blurEffect
        }
    }
}

private fun DrawScope.drawInnerSpecularStroke(
    outline: Outline,
    color: Color,
    strokeWidthPx: Float,
    cache: GlassEffectCache
) {
    val stroke = Stroke(width = strokeWidthPx)
    when (outline) {
        is Outline.Generic -> clipPath(outline.path) {
            drawOutline(outline = outline, color = color, style = stroke)
        }
        is Outline.Rounded -> {
            val clip = (cache.reusableClipPath ?: Path().also { cache.reusableClipPath = it }).apply {
                reset()
                addRoundRect(outline.roundRect)
            }
            clipPath(clip) {
                drawOutline(outline = outline, color = color, style = stroke)
            }
        }
        is Outline.Rectangle -> clipRect(
            left = outline.rect.left,
            top = outline.rect.top,
            right = outline.rect.right,
            bottom = outline.rect.bottom
        ) {
            drawOutline(outline = outline, color = color, style = stroke)
        }
    }
}

/**
 * True Liquid Glass container with G2 continuous corners, bleed-padded backdrop blur + AGSL edge
 * refraction, subtle chromatic dispersion, tonal tint, and directional specular rim border.
 * Compatible with SquircleShape, CircleShape, RoundedCornerShape, and RectangleShape.
 * Gracefully degrades to pure blur on API 31–32 and crisp tinted frost on API 26–30.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = SquircleShape(26.dp),
    cornerRadius: Dp = 26.dp,
    isCapsule: Boolean = false,
    style: GlassStyle = defaultComposerGlassStyle(),
    backdrop: GlassBackdropState? = LocalGlassBackdrop.current,
    shadowElevation: Dp = style.shadowElevationDp.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val palette = LocalAtomindPalette.current
    val isDark = palette.isDark
    val baseCanvasColor = palette.background
    val localGlassLayer = rememberGraphicsLayer()
    val effectCache = remember { GlassEffectCache() }
    var myOrigin by remember { mutableStateOf(Offset.Unspecified) }

    val blurPx = with(density) { style.blurRadiusDp.dp.toPx() }
    // Convert visual blur radius to Gaussian sigma (matches Skia/Compose BlurEffect calibration
    // so high-DPI 1440p screens keep approaching text & icons softly legible instead of grey soup).
    val blurSigma = if (blurPx > 0.5f) (blurPx * 0.38f + 0.4f).coerceIn(0.5f, 24f) else 0f
    val refractionPx = with(density) { style.refractionDp.dp.toPx() }
    val bevelPx = with(density) { style.bevelWidthDp.dp.toPx() }
    val requestedCornerPx = with(density) { cornerRadius.toPx() }
    val strokePx = with(density) { style.borderWidthDp.dp.toPx() }
    val innerStrokePx = with(density) { 0.75.dp.toPx() }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                if (myOrigin != pos) myOrigin = pos
            }
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = style.shadowColor,
                spotColor = style.shadowColor
            )
            .clip(shape)
            .drawWithContent {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) {
                    drawContent()
                    return@drawWithContent
                }
                val outline = shape.createOutline(size, layoutDirection, this)
                val backdropReady = backdrop != null && (backdrop.firstFrameReady || backdrop.hasRecorded)
                val canSample = backdropReady &&
                    !backdrop.isRecording &&
                    backdrop.sizePx.width > 0 &&
                    backdrop.sizePx.height > 0 &&
                    backdrop.originInRoot != Offset.Unspecified &&
                    myOrigin != Offset.Unspecified &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    w > 2f && h > 2f

                if (canSample) {
                    val offsetX = myOrigin.x - backdrop.originInRoot.x
                    val offsetY = myOrigin.y - backdrop.originInRoot.y
                    val minHalf = min(w, h) * 0.5f
                    val isRoundOutlineCapsule = outline is Outline.Rounded &&
                        outline.roundRect.topLeftCornerRadius.x >= minHalf * 0.96f &&
                        outline.roundRect.bottomRightCornerRadius.x >= minHalf * 0.96f
                    val effCapsule = isCapsule || isRoundOutlineCapsule
                    val effCorner = when {
                        outline is Outline.Rectangle -> 1f
                        effCapsule -> minHalf
                        outline is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x.coerceIn(1f, minHalf)
                        else -> requestedCornerPx.coerceIn(1f, minHalf)
                    }
                    val cornerExp = when {
                        outline is Outline.Rectangle -> 2.0f
                        effCapsule -> 2.0f
                        shape is SquircleShape -> 2.0f + 1.4f * shape.smoothing.coerceIn(0f, 1f)
                        else -> 2.0f
                    }

                    // Bleed margin lets blur kernel read real backdrop pixels just outside the
                    // glass edge so sliding content melts smoothly underneath the rim.
                    val padPx = if (blurSigma >= 0.5f) ceil(blurSigma * 0.95f).toInt().coerceIn(8, 48) else 4
                    val layerW = ceil(w).toInt().coerceAtLeast(2) + padPx * 2
                    val layerH = ceil(h).toInt().coerceAtLeast(2) + padPx * 2

                    localGlassLayer.renderEffect = effectCache.getOrCreate(
                        layerW = layerW,
                        layerH = layerH,
                        padPx = padPx,
                        glassW = w,
                        glassH = h,
                        cornerPx = effCorner,
                        cornerExp = cornerExp,
                        blurSigma = blurSigma,
                        refractionPx = refractionPx,
                        bevelPx = bevelPx,
                        dispersion = style.dispersion,
                        isDark = isDark
                    )

                    localGlassLayer.record(size = IntSize(layerW, layerH)) {
                        // Solid canvas base ensures alpha == 1.0 across the padded buffer (zero dark bleed).
                        drawRect(color = baseCanvasColor, size = Size(layerW.toFloat(), layerH.toFloat()))
                        withTransform({
                            translate(left = padPx.toFloat() - offsetX, top = padPx.toFloat() - offsetY)
                        }) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    withTransform({
                        translate(left = -padPx.toFloat(), top = -padPx.toFloat())
                    }) {
                        drawLayer(localGlassLayer)
                    }

                    // Single restrained tint glaze keeps foreground controls crisp while letting
                    // refracted text & colored icons breathe through behind the glass.
                    val glazeAlpha = (style.tint.alpha * if (isDark) 0.96f else 0.86f).coerceIn(0f, 1f)
                    drawRect(color = style.tint.copy(alpha = glazeAlpha))
                } else {
                    // Intentional frosted fallback on API 26–30 or initial pre-record layout frame.
                    drawRect(color = style.tint.copy(alpha = if (isDark) 0.92f else 0.94f))
                }

                // Ultra-subtle flat architectural grazing sheen (removed pillowy top/bottom dome wash).
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to style.highlightTopColor.copy(alpha = style.highlightTopColor.alpha * 0.08f),
                        0.18f to Color.Transparent,
                        1f to Color.Transparent
                    )
                )

                drawContent()

                // Single crisp flat hairline rim matching Claude's thin #3C3C3C glass edge.
                if (style.rimGradient) {
                    drawOutline(
                        outline = outline,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                style.highlightTopColor.copy(alpha = style.highlightTopColor.alpha * 0.72f),
                                style.borderColor,
                                style.borderColor.copy(alpha = style.borderColor.alpha * 0.85f),
                                style.highlightBottomColor.copy(alpha = style.highlightBottomColor.alpha * 0.65f)
                            ),
                            start = Offset.Zero,
                            end = Offset(w * 0.25f, h)
                        ),
                        style = Stroke(width = strokePx)
                    )
                } else {
                    drawOutline(
                        outline = outline,
                        color = style.borderColor,
                        style = Stroke(width = strokePx)
                    )
                }
            },
        content = content
    )
}

private fun DrawScope.drawEllipticalGlow(
    center: Offset,
    radiusX: Float,
    radiusY: Float,
    innerColor: Color,
    midColor: Color,
    outerColor: Color
) {
    if (radiusX <= 1f || radiusY <= 1f) return
    val baseRadius = radiusX
    val scaleY = radiusY / radiusX
    withTransform({
        scale(scaleX = 1f, scaleY = scaleY, pivot = center)
    }) {
        // 5-stop Gaussian-like falloff minimizes 8-bit OLED banding on pure-black dark mode.
        drawCircle(
            brush = Brush.radialGradient(
                0.00f to innerColor,
                0.24f to innerColor.copy(alpha = innerColor.alpha * 0.72f),
                0.50f to midColor.copy(alpha = midColor.alpha * 0.68f),
                0.76f to outerColor.copy(alpha = outerColor.alpha * 0.36f),
                1.00f to Color.Transparent,
                center = center,
                radius = baseRadius
            ),
            radius = baseRadius,
            center = center
        )
    }
}

/**
 * Dual-language ambient background glow with zero 120Hz recomposition (clock & thinking states
 * are read strictly inside the Canvas draw phase):
 * - AURORA + dark: Gemini-inspired pure-black canvas. Empty home shows a deep, restrained
 *   blue-indigo-violet horizon glow; once a conversation has messages the glow tucks below the
 *   bottom edge and fades to an almost imperceptible whisper so the transcript stays calm.
 * - AURORA + light: Crisp icy canvas with whisper-soft pastel horizon bloom.
 * - WARM + dark: Claude neutral graphite canvas (#181818) — completely quiet at rest (0Hz ambient
 *   redraws!), breathing a restrained terracotta rim glow only while thinking.
 * - WARM + light: Claude warm paper canvas (#FAF9F5) with a whisper of terracotta while thinking.
 */
@Composable
fun AmbientAtmosphereBackground(
    thinking: Boolean,
    modifier: Modifier = Modifier,
    hasMessages: Boolean = false
) {
    val palette = LocalAtomindPalette.current
    val clock = LocalAtomClock.current
    val isAurora = palette.style == DesignStyle.AURORA
    val thinkingState = animateFloatAsState(
        targetValue = if (thinking) 1f else 0f,
        animationSpec = tween(durationMillis = 720, easing = AtomindMotion.EmphasizedDecelerate),
        label = "ambientThinking"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val t = thinkingState.value

            if (isAurora) {
                val phase = clock?.breathPhase?.value ?: 0f
                val waveA = sin(phase * 2f * PI.toFloat())
                val waveB = cos(phase * 2f * PI.toFloat())

                // Gemini-calibrated restraint: home keeps a deep horizon glow (~0.19 alpha), while
                // chat tucks that glow below the bottom edge (pure-black OLED transcript, thinking
                // only lifts the residual whisper to ~0.11 — never a blue-violet searchlight).
                val chatMode = hasMessages
                if (chatMode) {
                    // Chat transcript stays virtually pure OLED black (no searchlight behind bubbles).
                    val chatAlpha = if (palette.isDark) 0.025f else 0.03f
                    val boost = 1f + 0.20f * t + 0.03f * waveA
                    drawEllipticalGlow(
                        center = Offset(w * (0.50f + 0.04f * waveA), h * (1.15f - 0.02f * t)),
                        radiusX = w * 1.00f,
                        radiusY = h * (0.18f + 0.02f * t),
                        innerColor = palette.auroraStart.copy(alpha = (chatAlpha * boost).coerceAtMost(0.045f)),
                        midColor = palette.auroraMid.copy(alpha = (chatAlpha * 0.65f * boost).coerceAtMost(0.03f)),
                        outerColor = palette.auroraStart.copy(alpha = (chatAlpha * 0.25f * boost).coerceAtMost(0.015f))
                    )
                } else {
                    // Empty home: exact Gemini two-corner ray construction:
                    // Shoot rays from screen center (cx, cy) through the bottom-left (0, h) and bottom-right (w, h)
                    // corners. Place each orb center sqrt(10) dp beyond its corner along that ray.
                    // Radius = perpendicular distance from orb center to the greeting horizontal line + 40 dp overshoot.
                    val cx = w * 0.5f
                    val cy = h * 0.5f
                    val halfDiag = hypot(cx, cy).coerceAtLeast(1f)
                    val extraBeyondCornerPx = sqrt(10f).dp.toPx()
                    val rayScale = (halfDiag + extraBeyondCornerPx) / halfDiag
                    // Gentle breathing sway without leaving the exact ray-calibrated zone.
                    val swayX = w * 0.015f * waveA
                    val swayY = h * 0.008f * waveB
                    val leftCenter = Offset(cx - cx * rayScale + swayX, cy + cy * rayScale - h * 0.02f * t + swayY)
                    val rightCenter = Offset(cx + cx * rayScale - swayX, cy + cy * rayScale - h * 0.02f * t - swayY)
                    // Greeting horizontal line matches the real rendered greeting band (~0.495h in screenshot).
                    val greetingLineY = (h - 100.dp.toPx()) * 0.5f + 44.dp.toPx()
                    val overshootPx = 40.dp.toPx()
                    val leftR = ((leftCenter.y - greetingLineY) + overshootPx).coerceAtLeast(w * 0.6f)
                    val rightR = ((rightCenter.y - greetingLineY) + overshootPx).coerceAtLeast(w * 0.6f)
                    val boost = 1f + 0.14f * t + 0.04f * waveA
                    val leftPeak = (if (palette.isDark) 0.56f else 0.22f) * boost
                    val rightPeak = (if (palette.isDark) 0.52f else 0.20f) * boost
                    // Draw true full-radius circular gradients directly (avoid double-darkened RGB x double-attenuated alpha
                    // which previously crushed the glow to #010206 by r=0.76 and hid the upper 40% of each circle!).
                    val leftBlue = Color(0xFF2D62FF)
                    val leftDeep = Color(0xFF1C3EB8)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.00f to leftBlue.copy(alpha = leftPeak.coerceAtMost(0.64f)),
                            0.30f to leftBlue.copy(alpha = (leftPeak * 0.78f).coerceAtMost(0.50f)),
                            0.58f to leftDeep.copy(alpha = (leftPeak * 0.46f).coerceAtMost(0.30f)),
                            0.80f to leftDeep.copy(alpha = (leftPeak * 0.19f).coerceAtMost(0.14f)),
                            0.93f to leftDeep.copy(alpha = (leftPeak * 0.06f).coerceAtMost(0.05f)),
                            1.00f to Color.Transparent,
                            center = leftCenter,
                            radius = leftR
                        ),
                        radius = leftR,
                        center = leftCenter
                    )
                    val rightViolet = Color(0xFF5A3AE0)
                    val rightDeep = Color(0xFF341F99)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.00f to rightViolet.copy(alpha = rightPeak.coerceAtMost(0.60f)),
                            0.30f to rightViolet.copy(alpha = (rightPeak * 0.78f).coerceAtMost(0.46f)),
                            0.58f to rightDeep.copy(alpha = (rightPeak * 0.46f).coerceAtMost(0.28f)),
                            0.80f to rightDeep.copy(alpha = (rightPeak * 0.19f).coerceAtMost(0.13f)),
                            0.93f to rightDeep.copy(alpha = (rightPeak * 0.06f).coerceAtMost(0.05f)),
                            1.00f to Color.Transparent,
                            center = rightCenter,
                            radius = rightR
                        ),
                        radius = rightR,
                        center = rightCenter
                    )
                }

                // While thinking on the empty home, keep the top authentically deep black with only a whisper of aura.
                if (t > 0.01f && !chatMode) {
                    val topAlpha = (if (palette.isDark) 0.045f else 0.035f) * t * (0.86f + 0.14f * waveA)
                    drawEllipticalGlow(
                        center = Offset(w * (0.52f + 0.09f * waveB), h * -0.04f),
                        radiusX = w * 1.05f,
                        radiusY = h * 0.22f,
                        innerColor = palette.auroraStart.copy(alpha = topAlpha),
                        midColor = palette.auroraMid.copy(alpha = topAlpha * 0.55f),
                        outerColor = palette.auroraEnd.copy(alpha = topAlpha * 0.25f)
                    )
                }
            } else {
                // WARM (Claude): pure neutral canvas at all times (no bottom thinking glow).
            }
        }
    }
}
