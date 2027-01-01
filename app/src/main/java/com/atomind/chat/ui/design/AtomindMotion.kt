package com.atomind.chat.ui.design

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Unified motion physics tokens for Atomind.
 * Tuned after Apple Fluid Interfaces & Claude's restrained critical-damping feel:
 * - spatial motion uses damping ~0.92–1.0 (silk-smooth, zero cartoonish bounce);
 * - effects (opacity/color) are critically damped and snappy;
 * - exits are always faster than entries.
 */
object AtomindMotion {
    // Material 3 emphasized curves
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val EmphasizedStandard = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    // Durations (ms)
    const val PressDownMs = 95
    const val QuickMs = 160
    const val EnterMs = 260
    const val ExitMs = 175
    const val SheetEnterMs = 300
    const val SheetExitMs = 210
    const val ThemeCrossfadeMs = 300
    const val MorphMs = 210
    const val NavPushMs = 320
    const val NavPopMs = 260

    // Spatial springs (restrained critical damping)
    fun <T> spatialDefault(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.96f,
        stiffness = 460f
    )

    fun <T> spatialFast(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.94f,
        stiffness = 780f
    )

    fun <T> spatialGentle(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.92f,
        stiffness = 280f
    )

    /** Gesture-release handoff spring (slight natural settle after flicking a drawer or carousel). */
    fun <T> gestureSettle(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.84f,
        stiffness = 380f
    )

    /** Effects (color/alpha): critically damped, never overshoots. */
    fun <T> effectDefault(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 1400f
    )

    fun <T> enterTween(durationMs: Int = EnterMs): FiniteAnimationSpec<T> =
        tween(durationMs, easing = EmphasizedDecelerate)

    fun <T> exitTween(durationMs: Int = ExitMs): FiniteAnimationSpec<T> =
        tween(durationMs, easing = EmphasizedAccelerate)

    fun intOffsetSpring(): FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = 0.96f,
        stiffness = 460f
    )

    /** Shared-axis horizontal push transition (forward navigation). */
    fun forwardNavTransform(): ContentTransform {
        return (
            slideInHorizontally(
                animationSpec = tween(NavPushMs, easing = EmphasizedDecelerate)
            ) { w -> (w * 0.22f).toInt() } +
                fadeIn(tween(220, easing = EmphasizedDecelerate))
            ).togetherWith(
            slideOutHorizontally(
                animationSpec = tween(NavPushMs, easing = EmphasizedDecelerate)
            ) { w -> -(w * 0.08f).toInt() } +
                fadeOut(tween(150, easing = EmphasizedAccelerate))
        )
    }

    /** Shared-axis horizontal pop transition (back navigation). */
    fun backNavTransform(): ContentTransform {
        return (
            slideInHorizontally(
                animationSpec = tween(NavPopMs, easing = EmphasizedDecelerate)
            ) { w -> -(w * 0.14f).toInt() } +
                fadeIn(tween(200, easing = EmphasizedDecelerate))
            ).togetherWith(
            slideOutHorizontally(
                animationSpec = tween(NavPopMs, easing = EmphasizedAccelerate)
            ) { w -> (w * 0.22f).toInt() } +
                fadeOut(tween(160, easing = EmphasizedAccelerate))
        )
    }

    /** Soft crossfade + subtle scale for root transitions (e.g. splash -> chat, onboarding -> chat). */
    fun rootFadeTransform(): ContentTransform {
        return (
            fadeIn(tween(340, easing = EmphasizedDecelerate)) +
                scaleIn(tween(360, easing = EmphasizedDecelerate), initialScale = 0.97f)
            ).togetherWith(
            fadeOut(tween(220, easing = EmphasizedAccelerate)) +
                scaleOut(tween(220, easing = EmphasizedAccelerate), targetScale = 1.015f)
        )
    }

    /** Crisp icon morph transition (Send <-> Stop <-> Mic, Copy <-> Check). */
    fun iconMorphTransform(): ContentTransform {
        return (
            scaleIn(tween(180, easing = EmphasizedDecelerate), initialScale = 0.72f) +
                fadeIn(tween(140, easing = EmphasizedDecelerate))
            ).togetherWith(
            scaleOut(tween(130, easing = EmphasizedAccelerate), targetScale = 0.72f) +
                fadeOut(tween(110, easing = EmphasizedAccelerate))
        )
    }
}

/**
 * Tactile micro-scale press indication that replaces the dead NoIndication globally.
 * Pressing down softly settles scale to ~0.965 with subtle dimming — calm, tactile, and
 * free of harsh Material ink splashes on glass/editorial surfaces.
 */
@Immutable
class PressScaleIndication(
    private val pressedScale: Float = 0.968f,
    private val pressedAlphaOverlay: Float = 0.045f
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressScaleNode(interactionSource, pressedScale, pressedAlphaOverlay)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PressScaleIndication) return false
        return pressedScale == other.pressedScale && pressedAlphaOverlay == other.pressedAlphaOverlay
    }

    override fun hashCode(): Int = 31 * pressedScale.hashCode() + pressedAlphaOverlay.hashCode()
}

private class PressScaleNode(
    private val interactionSource: InteractionSource,
    private val pressedScale: Float,
    private val pressedAlphaOverlay: Float
) : Modifier.Node(), DrawModifierNode {
    private val scale = Animatable(1f)
    private val dim = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collectLatest { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        launch { scale.animateTo(pressedScale, tween(AtomindMotion.PressDownMs, easing = FastOutSlowInEasing)) }
                        launch { dim.animateTo(pressedAlphaOverlay, tween(AtomindMotion.PressDownMs, easing = FastOutSlowInEasing)) }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        launch { scale.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 700f)) }
                        launch { dim.animateTo(0f, tween(180, easing = AtomindMotion.EmphasizedDecelerate)) }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val s = scale.value
        if (s == 1f && dim.value <= 0.001f) {
            drawContent()
            return
        }
        scale(scale = s, pivot = center) {
            this@draw.drawContent()
            if (dim.value > 0.001f) {
                drawRect(androidx.compose.ui.graphics.Color.Gray.copy(alpha = dim.value))
            }
        }
    }
}

/** Default press indication provided across the entire app (subtle tactile scale). */
val AtomindPressIndication: IndicationNodeFactory = PressScaleIndication(pressedScale = 0.968f, pressedAlphaOverlay = 0.04f)

/** Stronger tactile bounce for compact circular buttons & FABs. */
val AtomindCirclePressIndication: IndicationNodeFactory = PressScaleIndication(pressedScale = 0.91f, pressedAlphaOverlay = 0.06f)

/**
 * Single shared clock for all Atomind brand atoms & breathing halos so the transcript never
 * spawns dozens of independent infinite transitions during streaming.
 */
class AtomClock(
    val orbitDegrees: State<Float>,
    val breathPhase: State<Float>
)

val LocalAtomClock = staticCompositionLocalOf<AtomClock?> { null }

@Composable
fun ProvideAtomClock(content: @Composable () -> Unit) {
    val transition = rememberInfiniteTransition(label = "atomind-shared-clock")
    val orbit = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 3800, easing = LinearEasing)),
        label = "orbitDeg"
    )
    val breath = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = 3600, easing = LinearEasing)
        ),
        label = "breathPhase"
    )
    val clock = remember(orbit, breath) { AtomClock(orbit, breath) }
    CompositionLocalProvider(LocalAtomClock provides clock, content = content)
}