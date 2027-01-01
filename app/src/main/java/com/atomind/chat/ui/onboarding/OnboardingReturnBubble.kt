package com.atomind.chat.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import com.atomind.chat.ui.common.ThinkingAtomIcon
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * In-app draggable floating pill that lets users jump right back into
 * the onboarding guide after tapping Skip, Browse first, or jumping out
 * to configure one of the 4 API categories.
 */
@Composable
fun OnboardingReturnBubble(
    visible: Boolean,
    onReturn: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val marginPx = with(density) { 12.dp.toPx() }
        val topLimitPx = with(density) { 72.dp.toPx() }
        val bottomMarginPx = with(density) { 116.dp.toPx() }
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()

        var bubbleW by remember { mutableFloatStateOf(with(density) { 148.dp.toPx() }) }
        var bubbleH by remember { mutableFloatStateOf(with(density) { 44.dp.toPx() }) }
        var initialized by remember { mutableStateOf(false) }
        val offsetX = remember { Animatable(0f) }
        val offsetY = remember { Animatable(0f) }

        if (!initialized && maxW > 0f && maxH > 0f) {
            val initialX = (maxW - bubbleW - marginPx).coerceAtLeast(marginPx)
            val initialY = (maxH - bubbleH - bottomMarginPx).coerceAtLeast(topLimitPx)
            initialized = true
            scope.launch {
                offsetX.snapTo(initialX)
                offsetY.snapTo(initialY)
            }
        }

        AnimatedVisibility(
            visible = visible && initialized,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                .onSizeChanged { sz ->
                    bubbleW = sz.width.toFloat()
                    bubbleH = sz.height.toFloat()
                }
                .pointerInput(maxW, maxH, bubbleW, bubbleH) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val minX = marginPx
                            val maxX = (maxW - bubbleW - marginPx).coerceAtLeast(minX)
                            val minY = topLimitPx
                            val maxY = (maxH - bubbleH - marginPx).coerceAtLeast(minY)
                            scope.launch {
                                offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(minX, maxX))
                                offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(minY, maxY))
                            }
                        },
                        onDragEnd = {
                            val minX = marginPx
                            val maxX = (maxW - bubbleW - marginPx).coerceAtLeast(minX)
                            val targetX = if (offsetX.value + bubbleW / 2f < maxW / 2f) minX else maxX
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = targetX,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    )
                }
        ) {
            Surface(
                shape = CircleShape,
                color = palette.surfaceElevated.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                modifier = Modifier.shadow(10.dp, CircleShape)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                tap()
                                onReturn()
                            }
                            .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        ThinkingAtomIcon(
                            thinking = true,
                            tint = palette.textPrimary,
                            size = 22.dp,
                            dotColor = palette.accent,
                            nucleusColor = palette.accent,
                            orbitGapColor = palette.surfaceElevated
                        )
                        Text(
                            text = stringResource(R.string.onboarding_return_bubble),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable {
                                tap()
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.onboarding_return_dismiss),
                            tint = palette.textTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}