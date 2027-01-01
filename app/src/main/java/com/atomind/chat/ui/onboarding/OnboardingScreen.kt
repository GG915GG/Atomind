package com.atomind.chat.ui.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.atomind.chat.R
import com.atomind.chat.data.provider.ProviderRegistry
import com.atomind.chat.ui.common.ThinkingAtomIcon
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.LocalAtomClock
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.settings.ThemeSlider
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.buildPalette
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel
import com.atomind.chat.vm.Screen
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin

private const val PAGE_COUNT = 5

/**
 * First-run multi-step onboarding flow:
 * 0. Pick visual style (WARM vs AURORA) + Light / Dark / System with live preview.
 * 1. Multi-model aggregation & streaming chat.
 * 2. Multimodal capture & fluid input chrome.
 * 3. On-device Linux sandbox, long-term memory & encrypted privacy backup.
 * 4. Quick start: jump into provider setup, import history, or explore chat first.
 */
@Composable
fun OnboardingScreen(vm: AppViewModel, state: AppUiState) {
    val palette = LocalAtomindPalette.current
    val pagerState = rememberPagerState(
        initialPage = state.onboardingResumePage.coerceIn(0, PAGE_COUNT - 1),
        pageCount = { PAGE_COUNT }
    )
    val scope = rememberCoroutineScope()
    val tap = rememberTapFeedback()
    val clock = LocalAtomClock.current
    val isLastPage = pagerState.currentPage == PAGE_COUNT - 1
    val isFirstPage = pagerState.currentPage == 0

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importConversations(uri)
            vm.completeOnboarding(openProviders = false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // Soft breathing ambient glow synchronized with the active theme.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val phase = (clock?.breathPhase?.value ?: 0f) * 2f * PI.toFloat()
            val driftX = sin(phase) * size.width * 0.04f
            val driftY = cos(phase) * size.height * 0.025f
            val pulse = 0.92f + 0.08f * sin(phase)
            val isAurora = palette.style == DesignStyle.AURORA
            val alphaTop = when {
                isAurora && palette.isDark -> 0.34f
                isAurora -> 0.22f
                palette.isDark -> 0.14f
                else -> 0.18f
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.auroraStart.copy(alpha = alphaTop),
                        palette.auroraMid.copy(alpha = alphaTop * 0.45f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f + driftX, size.height * 0.14f + driftY),
                    radius = size.width * 0.85f * pulse
                ),
                radius = size.width * 0.85f * pulse,
                center = Offset(size.width * 0.5f + driftX, size.height * 0.14f + driftY)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = if (palette.isDark) 0.12f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.85f - driftX, size.height * 0.88f - driftY),
                    radius = size.width * 0.65f
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.85f - driftX, size.height * 0.88f - driftY)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: brand mark + Skip button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ThinkingAtomIcon(
                        thinking = true,
                        tint = palette.textPrimary,
                        size = 30.dp,
                        dotColor = palette.accent,
                        nucleusColor = palette.accent,
                        orbitGapColor = palette.background
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (!isLastPage) {
                    TextButton(
                        onClick = {
                            tap()
                            vm.browseFromOnboarding(pagerState.currentPage)
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_skip),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textSecondary
                        )
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }
            }

            // Main pager
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                beyondViewportPageCount = 1
            ) { page ->
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                val pageModifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val fraction = 1f - pageOffset.coerceIn(0f, 1f)
                        alpha = lerp(0.35f, 1f, fraction)
                        val scale = lerp(0.94f, 1f, fraction)
                        scaleX = scale
                        scaleY = scale
                        translationY = lerp(24f, 0f, fraction)
                    }

                Box(modifier = pageModifier) {
                    when (page) {
                        0 -> ThemeSelectionPage(vm, state)
                        1 -> ModelsFeaturePage()
                        2 -> MultimodalFeaturePage()
                        3 -> PrivacySandboxFeaturePage()
                        4 -> QuickStartPage(
                            presetCount = ProviderRegistry.presets.size,
                            llmReady = state.settings.providers.isNotEmpty(),
                            ttsReady = state.settings.qwenTtsApiKey.isNotBlank() || state.settings.ttsRoute == "local" || state.settings.providers.any { it.baseUrl.contains("deepseek", ignoreCase = true) && it.apiKey.isNotBlank() },
                            asrReady = state.settings.asrApiKey.isNotBlank() || state.settings.providers.any { it.baseUrl.contains("deepseek", ignoreCase = true) && it.apiKey.isNotBlank() },
                            searchReady = state.settings.searchRoute == "bing_free" || state.settings.searchRoute == "searxng" || state.settings.searchRoute == "custom" || state.settings.searchApiKey.isNotBlank() || (state.settings.searchRoute == "deepseek" && state.settings.providers.any { it.baseUrl.contains("deepseek", ignoreCase = true) && it.apiKey.isNotBlank() }),
                            onOpenApi = { target ->
                                tap()
                                vm.openProviderFromOnboarding(target, pagerState.currentPage)
                            },
                            onStartChat = {
                                tap()
                                vm.browseFromOnboarding(pagerState.currentPage)
                            },
                            onImport = {
                                tap()
                                importLauncher.launch(arrayOf("application/json", "text/plain", "text/markdown", "*/*"))
                            }
                        )
                    }
                }
            }

            // Bottom navigation & spring pill indicator
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PagerDotsIndicator(
                    count = PAGE_COUNT,
                    currentIndex = pagerState.currentPage
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isFirstPage) {
                        Surface(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .clickable {
                                    tap()
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            page = (pagerState.currentPage - 1).coerceAtLeast(0),
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = 380f
                                            )
                                        )
                                    }
                                },
                            shape = CircleShape,
                            color = palette.surfaceElevated,
                            border = BorderStroke(AtomindDimens.hairline, palette.border)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (!isLastPage) {
                        Button(
                            onClick = {
                                tap()
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        page = (pagerState.currentPage + 1).coerceAtMost(PAGE_COUNT - 1),
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = 380f
                                        )
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            shape = SquircleShape(AtomindDimens.fieldRadius),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            )
                        ) {
                            AnimatedContent(
                                targetState = isFirstPage,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(tween(180), 0.94f)) togetherWith
                                        (fadeOut(tween(120)) + scaleOut(tween(120), 0.96f))
                                },
                                label = "onb-cta-label"
                            ) { first ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (first) R.string.onboarding_continue else R.string.onboarding_next
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                tap()
                                vm.completeOnboarding(openProviders = true)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            shape = SquircleShape(AtomindDimens.fieldRadius),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_go_providers),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PagerDotsIndicator(count: Int, currentIndex: Int) {
    val palette = LocalAtomindPalette.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { idx ->
            val active = idx == currentIndex
            val width by animateDpAsState(
                targetValue = if (active) 26.dp else 7.dp,
                animationSpec = AtomindMotion.spatialDefault(),
                label = "onbDotWidth"
            )
            val color by animateColorAsState(
                targetValue = if (active) palette.accent else palette.borderStrong,
                animationSpec = tween(AtomindMotion.QuickMs),
                label = "onbDotColor"
            )
            Box(
                modifier = Modifier
                    .height(7.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/* ---------------------------------------------------------------- Page 0: Theme */

@Composable
private fun ThemeSelectionPage(vm: AppViewModel, state: AppUiState) {
    val palette = LocalAtomindPalette.current
    val activeStyle = DesignStyle.fromKey(state.settings.designStyle)
    val themeModes = listOf("system", "light", "dark")
    val currentMode = state.settings.themeMode.lowercase()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        StepEyebrow(
            icon = Icons.Outlined.Palette,
            text = stringResource(R.string.onboarding_step_theme_badge)
        )
        Text(
            text = stringResource(R.string.onboarding_step_theme_title),
            style = MaterialTheme.typography.displaySmall,
            color = palette.textPrimary
        )
        Text(
            text = stringResource(R.string.onboarding_step_theme_body),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )

        // Dual side-by-side live style preview cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OnboardingStyleCard(
                style = DesignStyle.WARM,
                title = stringResource(R.string.settings_design_style_warm),
                subtitle = stringResource(R.string.settings_design_style_warm_desc),
                isDarkPreview = palette.isDark,
                selected = activeStyle == DesignStyle.WARM,
                onClick = { vm.setDesignStyle(DesignStyle.WARM.storageKey) },
                modifier = Modifier.weight(1f)
            )
            OnboardingStyleCard(
                style = DesignStyle.AURORA,
                title = stringResource(R.string.settings_design_style_aurora),
                subtitle = stringResource(R.string.settings_design_style_aurora_desc),
                isDarkPreview = palette.isDark,
                selected = activeStyle == DesignStyle.AURORA,
                onClick = { vm.setDesignStyle(DesignStyle.AURORA.storageKey) },
                modifier = Modifier.weight(1f)
            )
        }

        // Brightness mode selector
        Surface(
            shape = SquircleShape(AtomindDimens.cardRadius),
            color = palette.surfaceElevated,
            border = BorderStroke(AtomindDimens.hairline, palette.border)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                ThemeSlider(
                    options = listOf(
                        stringResource(R.string.theme_system),
                        stringResource(R.string.theme_light),
                        stringResource(R.string.theme_dark)
                    ),
                    selectedIndex = themeModes.indexOf(currentMode).coerceAtLeast(0),
                    onSelect = { index -> vm.setThemeMode(themeModes[index]) }
                )
            }
        }

        // Explicit note that theme can always be changed later
        Surface(
            shape = SquircleShape(14.dp),
            color = palette.accentSoft
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.onboarding_theme_later_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun OnboardingStyleCard(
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
    val clock = LocalAtomClock.current
    val borderColor by animateColorAsState(
        targetValue = if (selected) activePalette.accent else activePalette.border,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "onbStyleBorder"
    )
    val shape = SquircleShape(22.dp)

    Surface(
        modifier = modifier
            .clip(shape)
            .clickable { tap(); onClick() },
        shape = shape,
        color = activePalette.surfaceElevated,
        border = BorderStroke(if (selected) 2.dp else AtomindDimens.hairline, borderColor)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(SquircleShape(14.dp))
                    .background(preview.background)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val phase = (clock?.breathPhase?.value ?: 0f) * 2f * PI.toFloat()
                    if (style == DesignStyle.AURORA) {
                        val glowShift = sin(phase) * w * 0.08f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    preview.auroraStart.copy(alpha = if (isDarkPreview) 0.62f else 0.30f),
                                    preview.auroraMid.copy(alpha = if (isDarkPreview) 0.32f else 0.14f),
                                    Color.Transparent
                                ),
                                center = Offset(w * 0.55f + glowShift, h * 0.96f),
                                radius = w * 0.80f
                            ),
                            radius = w * 0.80f,
                            center = Offset(w * 0.55f + glowShift, h * 0.96f)
                        )
                    } else {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    preview.accent.copy(alpha = if (isDarkPreview) 0.18f else 0.14f),
                                    Color.Transparent
                                ),
                                center = Offset(w * 0.18f, h * 0.18f),
                                radius = w * 0.55f
                            ),
                            radius = w * 0.55f,
                            center = Offset(w * 0.18f, h * 0.18f)
                        )
                    }
                    // Top bar dots
                    drawCircle(preview.textTertiary.copy(alpha = 0.45f), 4f, Offset(w * 0.12f, h * 0.10f))
                    drawRoundRect(
                        color = preview.textTertiary.copy(alpha = 0.3f),
                        topLeft = Offset(w * 0.30f, h * 0.078f),
                        size = Size(w * 0.40f, h * 0.045f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    // User bubble
                    drawRoundRect(
                        color = preview.userBubble,
                        topLeft = Offset(w * 0.40f, h * 0.22f),
                        size = Size(w * 0.50f, h * 0.16f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    // AI reply lines
                    drawRoundRect(
                        color = preview.textPrimary.copy(alpha = 0.48f),
                        topLeft = Offset(w * 0.10f, h * 0.46f),
                        size = Size(w * 0.72f, h * 0.052f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = preview.textSecondary.copy(alpha = 0.38f),
                        topLeft = Offset(w * 0.10f, h * 0.56f),
                        size = Size(w * 0.52f, h * 0.052f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    // Composer glass pill
                    drawRoundRect(
                        color = preview.glassTintStrong,
                        topLeft = Offset(w * 0.08f, h * 0.75f),
                        size = Size(w * 0.84f, h * 0.16f),
                        cornerRadius = CornerRadius(20f, 20f)
                    )
                    drawCircle(
                        color = preview.accent,
                        radius = h * 0.048f,
                        center = Offset(w * 0.84f, h * 0.83f)
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = preview.accent,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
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
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = activePalette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = activePalette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/* ---------------------------------------------------------------- Page 1: Multi-Model */

@Composable
private fun ModelsFeaturePage() {
    val palette = LocalAtomindPalette.current
    val clock = LocalAtomClock.current

    FeaturePageShell(
        eyebrowIcon = Icons.Outlined.AutoAwesome,
        eyebrow = stringResource(R.string.onboarding_step_models_badge),
        title = stringResource(R.string.onboarding_step_models_title),
        body = stringResource(R.string.onboarding_step_models_body),
        illustration = {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val phase = (clock?.breathPhase?.value ?: 0f) * 2f * PI.toFloat()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val rOuter = minOf(size.width, size.height) * 0.36f
                    val rInner = rOuter * 0.58f

                    // Soft orbital rings
                    drawCircle(
                        color = palette.accent.copy(alpha = 0.14f),
                        radius = rOuter,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = palette.borderStrong.copy(alpha = 0.55f),
                        radius = rInner,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Streaming wave core accent
                    val glowR = rInner * (0.85f + 0.10f * sin(phase))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(palette.accent.copy(alpha = 0.28f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = glowR
                        ),
                        radius = glowR,
                        center = Offset(cx, cy)
                    )

                    // Orbiting provider dots
                    val colors = listOf(palette.accent, palette.auroraMid, palette.success, palette.warning)
                    colors.forEachIndexed { idx, c ->
                        val angle = phase * 0.5f + idx * (PI.toFloat() / 2f)
                        val px = cx + cos(angle) * rOuter
                        val py = cy + sin(angle) * rOuter
                        drawCircle(color = c.copy(alpha = 0.25f), radius = 14.dp.toPx(), center = Offset(px, py))
                        drawCircle(color = c, radius = 5.dp.toPx(), center = Offset(px, py))
                    }
                }
                ThinkingAtomIcon(
                    thinking = true,
                    tint = palette.textPrimary,
                    size = 58.dp,
                    dotColor = palette.accent,
                    nucleusColor = palette.accent,
                    orbitGapColor = palette.surfaceElevated
                )
            }
        },
        highlights = listOf(
            FeatureHighlight(Icons.Outlined.AutoAwesome, stringResource(R.string.onboarding_models_h1)),
            FeatureHighlight(Icons.Outlined.Memory, stringResource(R.string.onboarding_models_h2)),
            FeatureHighlight(Icons.Outlined.Terminal, stringResource(R.string.onboarding_models_h3))
        ),
        chips = listOf("OpenAI", "Claude", "Gemini", "DeepSeek", "Qwen", "Ollama")
    )
}

/* ---------------------------------------------------------------- Page 2: Multimodal */

@Composable
private fun MultimodalFeaturePage() {
    val palette = LocalAtomindPalette.current
    val clock = LocalAtomClock.current

    FeaturePageShell(
        eyebrowIcon = Icons.Outlined.PhotoLibrary,
        eyebrow = stringResource(R.string.onboarding_step_media_badge),
        title = stringResource(R.string.onboarding_step_media_title),
        body = stringResource(R.string.onboarding_step_media_body),
        illustration = {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val phase = (clock?.breathPhase?.value ?: 0f) * 2f * PI.toFloat()
                    val w = size.width
                    val h = size.height
                    val barCount = 15
                    val totalWidth = w * 0.62f
                    val step = totalWidth / barCount
                    val startX = (w - totalWidth) / 2f + step / 2f
                    val cy = h * 0.56f

                    // Subtle floating photo frames behind the waveform
                    drawRoundRect(
                        color = palette.accentSoft,
                        topLeft = Offset(w * 0.14f, h * 0.18f),
                        size = Size(w * 0.24f, h * 0.28f),
                        cornerRadius = CornerRadius(18f, 18f)
                    )
                    drawRoundRect(
                        color = palette.auroraMid.copy(alpha = if (palette.isDark) 0.24f else 0.16f),
                        topLeft = Offset(w * 0.62f, h * 0.14f),
                        size = Size(w * 0.24f, h * 0.26f),
                        cornerRadius = CornerRadius(18f, 18f)
                    )

                    // Floating composer glass bar
                    drawRoundRect(
                        color = palette.surface,
                        topLeft = Offset(w * 0.10f, h * 0.40f),
                        size = Size(w * 0.80f, h * 0.34f),
                        cornerRadius = CornerRadius(30f, 30f)
                    )
                    drawRoundRect(
                        color = palette.borderStrong.copy(alpha = 0.45f),
                        topLeft = Offset(w * 0.10f, h * 0.40f),
                        size = Size(w * 0.80f, h * 0.34f),
                        cornerRadius = CornerRadius(30f, 30f),
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Breathing audio waveform bars
                    for (i in 0 until barCount) {
                        val norm = (i - barCount / 2f).absoluteValue / (barCount / 2f)
                        val envelope = (1f - norm * 0.68f).coerceAtLeast(0.2f)
                        val wave = 0.45f + 0.55f * ((sin(phase * 1.4f + i * 0.55f) + 1f) / 2f)
                        val barH = (h * 0.19f) * envelope * wave
                        val x = startX + i * step
                        drawLine(
                            color = if (i % 3 == 0) palette.accent else palette.textPrimary.copy(alpha = 0.65f),
                            start = Offset(x, cy - barH / 2f),
                            end = Offset(x, cy + barH / 2f),
                            strokeWidth = 3.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        },
        highlights = listOf(
            FeatureHighlight(Icons.Outlined.PhotoLibrary, stringResource(R.string.onboarding_media_h1)),
            FeatureHighlight(Icons.Outlined.CameraAlt, stringResource(R.string.onboarding_media_h2)),
            FeatureHighlight(Icons.Outlined.GraphicEq, stringResource(R.string.onboarding_media_h3))
        )
    )
}

/* ---------------------------------------------------------------- Page 3: Privacy & Sandbox */

@Composable
private fun PrivacySandboxFeaturePage() {
    val palette = LocalAtomindPalette.current
    val clock = LocalAtomClock.current

    FeaturePageShell(
        eyebrowIcon = Icons.Outlined.Lock,
        eyebrow = stringResource(R.string.onboarding_step_privacy_badge),
        title = stringResource(R.string.onboarding_step_privacy_title),
        body = stringResource(R.string.onboarding_step_privacy_body),
        illustration = {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val phase = (clock?.breathPhase?.value ?: 0f) * 2f * PI.toFloat()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val s = minOf(size.width, size.height) * 0.28f
                    val pulse = 1f + 0.05f * sin(phase)

                    // Subtle shield halo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(palette.success.copy(alpha = 0.24f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = s * 1.9f * pulse
                        ),
                        radius = s * 1.9f * pulse,
                        center = Offset(cx, cy)
                    )

                    // Crisp shield silhouette
                    val shield = Path().apply {
                        moveTo(cx, cy - s * 1.05f)
                        lineTo(cx + s * 0.88f, cy - s * 0.65f)
                        cubicTo(
                            cx + s * 0.88f, cy + s * 0.15f,
                            cx + s * 0.45f, cy + s * 0.72f,
                            cx, cy + s * 1.08f
                        )
                        cubicTo(
                            cx - s * 0.45f, cy + s * 0.72f,
                            cx - s * 0.88f, cy + s * 0.15f,
                            cx - s * 0.88f, cy - s * 0.65f
                        )
                        close()
                    }
                    drawPath(path = shield, color = palette.surface)
                    drawPath(
                        path = shield,
                        color = palette.success,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Small accent dot terminal indicator inside shield
                    drawLine(
                        color = palette.accent,
                        start = Offset(cx - s * 0.24f, cy - s * 0.08f),
                        end = Offset(cx - s * 0.04f, cy + s * 0.08f),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = palette.accent,
                        start = Offset(cx - s * 0.04f, cy + s * 0.08f),
                        end = Offset(cx - s * 0.24f, cy + s * 0.24f),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = palette.textPrimary.copy(alpha = 0.7f),
                        start = Offset(cx + s * 0.04f, cy + s * 0.24f),
                        end = Offset(cx + s * 0.30f, cy + s * 0.24f),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        },
        highlights = listOf(
            FeatureHighlight(Icons.Outlined.Terminal, stringResource(R.string.onboarding_privacy_h1)),
            FeatureHighlight(Icons.Outlined.Memory, stringResource(R.string.onboarding_privacy_h2)),
            FeatureHighlight(Icons.Outlined.Lock, stringResource(R.string.onboarding_privacy_h3))
        )
    )
}

/* ---------------------------------------------------------------- Page 4: Quick Start */

@Composable
private fun QuickStartPage(
    presetCount: Int,
    llmReady: Boolean,
    ttsReady: Boolean,
    asrReady: Boolean,
    searchReady: Boolean,
    onOpenApi: (Screen) -> Unit,
    onStartChat: () -> Unit,
    onImport: () -> Unit
) {
    val palette = LocalAtomindPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(Modifier.height(22.dp))
        Box(
            modifier = Modifier
                .size(116.dp)
                .clip(SquircleShape(34.dp))
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            ThinkingAtomIcon(
                thinking = true,
                hero = true,
                tint = palette.textPrimary,
                size = 68.dp,
                dotColor = palette.accent,
                nucleusColor = palette.accent,
                orbitGapColor = palette.surfaceElevated
            )
        }
        StepEyebrow(
            icon = Icons.Outlined.RocketLaunch,
            text = stringResource(R.string.onboarding_step_ready_badge)
        )
        Text(
            text = stringResource(R.string.onboarding_step_ready_title),
            style = MaterialTheme.typography.displaySmall,
            color = palette.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.onboarding_step_ready_body, presetCount),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(4.dp))
        Surface(
            shape = SquircleShape(AtomindDimens.cardRadius),
            color = palette.surfaceElevated,
            border = BorderStroke(AtomindDimens.hairline, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_api_grid_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OnboardingApiCard(
                        icon = Icons.Outlined.AutoAwesome,
                        title = stringResource(R.string.providers_llm_tab),
                        configured = llmReady,
                        onClick = { onOpenApi(Screen.LlmProviders) },
                        modifier = Modifier.weight(1f)
                    )
                    OnboardingApiCard(
                        icon = Icons.Outlined.RecordVoiceOver,
                        title = stringResource(R.string.providers_tts_tab),
                        configured = ttsReady,
                        onClick = { onOpenApi(Screen.TtsProviders) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OnboardingApiCard(
                        icon = Icons.Outlined.Mic,
                        title = stringResource(R.string.providers_asr_tab),
                        configured = asrReady,
                        onClick = { onOpenApi(Screen.AsrProviders) },
                        modifier = Modifier.weight(1f)
                    )
                    OnboardingApiCard(
                        icon = Icons.Outlined.TravelExplore,
                        title = stringResource(R.string.providers_search_tab),
                        configured = searchReady,
                        onClick = { onOpenApi(Screen.SearchProviders) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Surface(
            shape = SquircleShape(AtomindDimens.cardRadius),
            color = palette.surfaceElevated,
            border = BorderStroke(AtomindDimens.hairline, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_ready_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = onStartChat,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = SquircleShape(AtomindDimens.fieldRadius),
                    border = BorderStroke(AtomindDimens.hairline, palette.borderStrong)
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_browse_first),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary
                    )
                }
                TextButton(
                    onClick = onImport,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileUpload,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.onboarding_import),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun OnboardingApiCard(
    icon: ImageVector,
    title: String,
    configured: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = SquircleShape(AtomindDimens.fieldRadius),
        color = if (configured) palette.accentSoft else palette.surface,
        border = BorderStroke(
            AtomindDimens.hairline,
            if (configured) palette.accent.copy(alpha = 0.5f) else palette.border
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (configured) palette.accent else palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = stringResource(
                        if (configured) R.string.onboarding_api_configured
                        else R.string.onboarding_api_tap_setup
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (configured) palette.accent else palette.textTertiary,
                    maxLines = 1
                )
            }
            if (configured) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/* ---------------------------------------------------------------- Shared building blocks */

private data class FeatureHighlight(val icon: ImageVector, val label: String)

@Composable
private fun FeaturePageShell(
    eyebrowIcon: ImageVector,
    eyebrow: String,
    title: String,
    body: String,
    illustration: @Composable () -> Unit,
    highlights: List<FeatureHighlight>,
    chips: List<String> = emptyList()
) {
    val palette = LocalAtomindPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp),
            shape = SquircleShape(26.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(AtomindDimens.hairline, palette.border)
        ) {
            illustration()
        }
        StepEyebrow(icon = eyebrowIcon, text = eyebrow)
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = palette.textPrimary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )
        if (chips.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                chips.forEach { chip ->
                    Text(
                        text = chip,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = palette.accent,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(SquircleShape(AtomindDimens.chipRadius))
                            .background(palette.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Surface(
            shape = SquircleShape(AtomindDimens.cardRadius),
            color = palette.surfaceElevated,
            border = BorderStroke(AtomindDimens.hairline, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                highlights.forEach { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(SquircleShape(10.dp))
                                .background(palette.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun StepEyebrow(icon: ImageVector, text: String) {
    val palette = LocalAtomindPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(SquircleShape(AtomindDimens.chipRadius))
            .background(palette.accentSoft)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = palette.accent,
            fontWeight = FontWeight.SemiBold
        )
    }
}
