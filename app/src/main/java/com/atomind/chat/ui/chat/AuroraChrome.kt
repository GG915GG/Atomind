package com.atomind.chat.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atomind.chat.R
import com.atomind.chat.data.model.ConversationSummary
import com.atomind.chat.data.model.Efforts
import com.atomind.chat.data.model.ModelInfo
import com.atomind.chat.ui.common.AtomindIconButton
import com.atomind.chat.ui.common.AutoSpeakIcon
import com.atomind.chat.ui.common.LocalAtomSpinAlways
import com.atomind.chat.ui.common.MenuLinesIcon
import com.atomind.chat.ui.common.NewChatIcon
import com.atomind.chat.ui.common.ThinkingAtomIcon
import com.atomind.chat.ui.common.UserAvatar
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.design.AtomindCirclePressIndication
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.vm.AppUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Gemini-faithful UI chrome dedicated exclusively to DesignStyle.AURORA.
 * Keeps WARM (Claude editorial paper/charcoal) 100% untouched.
 */

/** Equal two-bar minimalist menu icon seen in the Gemini top-left header. */
@Composable
internal fun AuroraMenuBarsIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (h * 0.082f).coerceAtLeast(1.7f)
        val x0 = w * 0.16f
        val x1 = w * 0.84f
        drawLine(tint, Offset(x0, h * 0.36f), Offset(x1, h * 0.36f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(x0, h * 0.64f), Offset(x1, h * 0.64f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** Gemini-style top header: flat icon buttons, no circular glass pills, model switcher at top-left. */
@Composable
internal fun AuroraTopBar(
    emptyChat: Boolean,
    currentModel: ModelInfo?,
    effortId: String?,
    modelMenuOpen: Boolean,
    incognito: Boolean,
    readAloud: Boolean,
    autoSpeak: Boolean,
    webSearch: Boolean,
    onOpenDrawer: () -> Unit,
    onToggleModelMenu: () -> Unit,
    onToggleIncognito: () -> Unit,
    onNewChat: () -> Unit,
    onOpenOptions: () -> Unit,
    onToggleAutoSpeak: () -> Unit,
    onToggleSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    val appName = stringResource(R.string.app_name)
    val modelLabel = remember(currentModel, effortId) {
        val base = currentModel?.displayName?.ifBlank { currentModel.id } ?: ""
        val eff = effortId?.takeIf { it.isNotBlank() && it != Efforts.NONE }
        when {
            base.isBlank() -> ""
            eff != null -> "$base · ${eff.replaceFirstChar { it.uppercase(Locale.ROOT) }}"
            else -> base
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Flat two-line menu button (no circle background, matching Gemini video)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = AtomindCirclePressIndication
                ) { tap(); onOpenDrawer() }
                .semantics { contentDescription = appName },
            contentAlignment = Alignment.Center
        ) {
            AuroraMenuBarsIcon(tint = palette.textPrimary, size = 22.dp)
        }

        Spacer(Modifier.width(4.dp))

        // Top-left Model Switcher only (no persistent "Atomind" brand prefix taking up width).
        // Single weight(1f) Box gives the model name 100% of free header width without clipping the chevron.
        val headerLabel = modelLabel.ifEmpty { stringResource(R.string.chat_select_model) }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { tap(); onToggleModelMenu() }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Default,
                        fontWeight = FontWeight.Medium,
                        fontSize = 17.sp,
                        letterSpacing = (-0.2).sp
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.chat_select_model),
                    tint = if (modelMenuOpen) palette.textPrimary else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Right cluster (faithful to Gemini video):
        // Evenly spaced 3-icon right cluster (MoreHoriz dropped so model + effort get more room):
        // Web search globe + optional Auto-speak + Incognito (home) / New Chat (chat)
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val searchBg by animateColorAsState(
                targetValue = if (webSearch) palette.accentSoft else Color.Transparent,
                animationSpec = tween(AtomindMotion.QuickMs),
                label = "auroraTopSearchBg"
            )
            val searchTint by animateColorAsState(
                targetValue = if (webSearch) palette.accent else palette.textPrimary.copy(alpha = 0.88f),
                animationSpec = tween(AtomindMotion.QuickMs),
                label = "auroraTopSearchTint"
            )
            val searchDesc = stringResource(if (webSearch) R.string.chat_search_on else R.string.chat_search_off)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(searchBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = AtomindCirclePressIndication
                    ) { tap(); onToggleSearch() }
                    .semantics { contentDescription = searchDesc },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = null,
                    tint = searchTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            if (!emptyChat && readAloud) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = AtomindCirclePressIndication
                        ) { tap(); onToggleAutoSpeak() },
                    contentAlignment = Alignment.Center
                ) {
                    AutoSpeakIcon(
                        enabled = autoSpeak,
                        tint = if (autoSpeak) palette.accent else palette.textPrimary,
                        size = 22.dp
                    )
                }
            }

            if (emptyChat) {
                val incDesc = stringResource(R.string.drawer_temp_chat)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = AtomindCirclePressIndication
                        ) { tap(); onToggleIncognito() }
                        .semantics { contentDescription = incDesc },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = if (incognito) palette.accent else palette.textPrimary.copy(alpha = 0.88f),
                        modifier = Modifier.size(21.dp)
                    )
                }
            } else {
                val newChatDesc = stringResource(R.string.action_new_chat)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = AtomindCirclePressIndication
                        ) { tap(); onNewChat() }
                        .semantics { contentDescription = newChatDesc },
                    contentAlignment = Alignment.Center
                ) {
                    NewChatIcon(tint = palette.textPrimary, size = 23.dp)
                }
            }
        }
    }
}

/** Gemini-style centered empty-home hero: clean sans-serif greeting below the steady-orbit Atomind mark. */
@Composable
internal fun AuroraEmptyHomeHero(
    greetingText: String,
    thinking: Boolean,
    incognito: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 32.dp)
    ) {
        ThinkingAtomIcon(
            thinking = thinking || LocalAtomSpinAlways.current,
            hero = true,
            tint = palette.textPrimary,
            size = 68.dp,
            dotColor = palette.auroraStart,
            nucleusColor = palette.auroraMid,
            orbitGapColor = palette.background
        )
        Spacer(Modifier.height(18.dp))
        AnimatedContent(
            targetState = greetingText,
            transitionSpec = {
                fadeIn(tween(320, easing = AtomindMotion.EmphasizedDecelerate))
                    .togetherWith(fadeOut(tween(180)))
            },
            label = "auroraGreetingFade"
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Default,
                    fontWeight = FontWeight.Normal,
                    fontSize = 27.sp,
                    lineHeight = 36.sp,
                    letterSpacing = (-0.3).sp
                ),
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
        }
        if (incognito) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.drawer_incognito_on),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent
                )
            }
        }
    }
}

/**
 * Compact Gemini-style top-left anchored model & thinking-effort dropdown menu.
 * Faithful to the user's video: dark rounded surface (#202124), crisp checkmark on active row,
 * two-level navigation into full provider/model search or effort picker.
 */
@Composable
internal fun AuroraModelDropdown(
    state: AppUiState,
    level: Int,
    query: String,
    onQuery: (String) -> Unit,
    onLevel: (Int) -> Unit,
    onPickModel: (String, String) -> Unit,
    onPickEffort: (String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val settings = state.settings
    val currentModel = state.currentModel
    val effort = state.conversation?.effortId
    val effortText = if (effort.isNullOrBlank() || effort == Efforts.NONE) stringResource(R.string.chat_effort_off)
    else effort.replaceFirstChar { it.uppercase(Locale.ROOT) }
    val menuShape = remember { RoundedCornerShape(16.dp) }

    Surface(
        modifier = modifier
            .widthIn(min = 240.dp, max = 304.dp)
            .animateContentSize(AtomindMotion.spatialFast()),
        shape = menuShape,
        color = palette.surface,
        shadowElevation = 10.dp,
        border = BorderStroke(AtomindDimens.hairline, palette.border)
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            AnimatedContent(
                targetState = level,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally(tween(200, easing = AtomindMotion.EmphasizedDecelerate)) { it / 4 } + fadeIn(tween(160)))
                            .togetherWith(slideOutHorizontally(tween(140)) { -it / 5 } + fadeOut(tween(110)))
                    } else {
                        (slideInHorizontally(tween(200, easing = AtomindMotion.EmphasizedDecelerate)) { -it / 4 } + fadeIn(tween(160)))
                            .togetherWith(slideOutHorizontally(tween(140)) { it / 5 } + fadeOut(tween(110)))
                    }
                },
                label = "auroraModelMenuLevel"
            ) { lvl ->
                Column {
                    if (lvl > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLevel(0) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(
                                    if (lvl == 1) R.string.chat_models_label else R.string.chat_model_effort_label
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textPrimary
                            )
                        }
                        HorizontalDivider(thickness = AtomindDimens.hairline, color = palette.dividerSubtle)
                    }
                    when (lvl) {
                        0 -> {
                            // Level 0: quick summary rows mirroring Gemini's compact dropdown
                            AuroraMenuOptionRow(
                                selected = true,
                                title = currentModel?.displayName?.ifBlank { currentModel.id } ?: stringResource(R.string.chat_select_model),
                                subtitle = stringResource(R.string.chat_models_label),
                                onClick = { onLevel(1) }
                            )
                            AuroraMenuOptionRow(
                                selected = !effort.isNullOrBlank() && effort != Efforts.NONE,
                                title = stringResource(R.string.chat_model_effort_label),
                                subtitle = effortText,
                                onClick = { onLevel(2) }
                            )
                        }
                        1 -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = query,
                                    onValueChange = onQuery,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                                    cursorBrush = SolidColor(palette.accent),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        if (query.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.chat_model_search),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.textTertiary
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }
                            HorizontalDivider(thickness = AtomindDimens.hairline, color = palette.dividerSubtle)
                            val shownProviders = settings.providers.filter {
                                !settings.chatProvidersConfigured || settings.chatProviders.contains(it.id)
                            }
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 280.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                for (provider in shownProviders) {
                                    val enabled = settings.enabledModels[provider.id]
                                    val models = state.modelsByProvider[provider.id].orEmpty()
                                        .filter { enabled == null || enabled.contains(it.id) }
                                        .filter {
                                            query.isBlank() ||
                                                it.displayName.contains(query, ignoreCase = true) ||
                                                it.id.contains(query, ignoreCase = true)
                                        }
                                    if (models.isEmpty()) continue
                                    Text(
                                        text = provider.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textTertiary,
                                        modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp)
                                    )
                                    for (model in models) {
                                        val selected = currentModel?.providerId == model.providerId && currentModel.id == model.id
                                        AuroraMenuOptionRow(
                                            selected = selected,
                                            title = model.displayName.ifBlank { model.id },
                                            subtitle = if (model.displayName.isNotBlank() && model.displayName != model.id) model.id else null,
                                            onClick = { onPickModel(model.providerId, model.id) }
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            val levels = (currentModel?.efforts.orEmpty())
                                .ifEmpty { listOf(Efforts.NONE, Efforts.LOW, Efforts.HIGH, Efforts.MAX) }
                            val cleaned = levels.filter { it.isNotBlank() }
                                .let { if (it.contains(Efforts.NONE) || it.isEmpty()) it else listOf(Efforts.NONE) + it }
                            for (item in cleaned.distinct()) {
                                val label = if (item == Efforts.NONE) stringResource(R.string.chat_effort_off)
                                else item.replaceFirstChar { it.uppercase(Locale.ROOT) }
                                val selected = (effort.isNullOrBlank() && item == Efforts.NONE) || effort == item
                                AuroraMenuOptionRow(
                                    selected = selected,
                                    title = label,
                                    subtitle = null,
                                    onClick = { onPickEffort(item); onDismiss() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuroraMenuOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String?,
    onClick: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.CenterStart) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                ),
                color = if (selected) palette.textPrimary else palette.textPrimary.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Compact web-search mode pill matching Gemini's centered floating chips above the composer. */
@Composable
internal fun AuroraWebSearchChip(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    val bg by animateColorAsState(
        targetValue = if (enabled) palette.surface else Color.Transparent,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "auroraSearchChipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (enabled) palette.textPrimary else palette.textSecondary,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "auroraSearchChipFg"
    )
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .clickable { tap(); onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Language,
            contentDescription = null,
            tint = if (enabled) palette.accent else fg,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = stringResource(if (enabled) R.string.chat_search_on else R.string.chat_search_label),
            style = MaterialTheme.typography.labelMedium,
            color = fg
        )
    }
}

private enum class AuroraTimeBucket { TODAY, YESTERDAY, WEEK, OLDER }

/**
 * Gemini-faithful OLED drawer:
 * - Pure black (#000000) background in dark mode / crisp ice white in light mode
 * - Clean sans-serif header with right-aligned Search toggle & Close button
 * - Full-bleed flat conversation list with dark capsule highlight (#1B1C1E) on active item
 * - Bottom footer: circular Settings icon button + Incognito pill + blue 'New chat' pill CTA
 */
@Composable
internal fun AuroraDrawerContent(
    summaries: List<ConversationSummary>,
    currentConversationId: String?,
    nickname: String,
    avatarPath: String = "",
    incognito: Boolean,
    focusSearchSignal: Int,
    onNewChat: () -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onRename: (ConversationSummary) -> Unit,
    onSystemPromptFor: (ConversationSummary) -> Unit,
    onSettings: () -> Unit,
    onProfile: (() -> Unit)? = null,
    onToggleIncognito: () -> Unit,
    onSystemPromptIncognito: () -> Unit,
    onCloseDrawer: () -> Unit,
    onTranslate: (() -> Unit)? = null,
    onRpLibrary: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    var searchQuery by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ConversationSummary?>(null) }
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(focusSearchSignal) {
        if (focusSearchSignal > 0) {
            searchOpen = true
            runCatching { searchFocus.requestFocus() }
        }
    }

    val filtered = remember(summaries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) summaries
        else summaries.filter {
            it.title.contains(q, ignoreCase = true) || it.preview.contains(q, ignoreCase = true)
        }
    }

    val grouped = remember(filtered) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val yesterday = today.minusDays(1)
        val weekAgo = today.minusDays(7)
        val buckets = linkedMapOf<AuroraTimeBucket, MutableList<ConversationSummary>>()
        for (s in filtered) {
            val date = Instant.ofEpochMilli(s.updatedAt.coerceAtLeast(0L)).atZone(zone).toLocalDate()
            val bucket = when {
                !date.isBefore(today) -> AuroraTimeBucket.TODAY
                date == yesterday -> AuroraTimeBucket.YESTERDAY
                !date.isBefore(weekAgo) -> AuroraTimeBucket.WEEK
                else -> AuroraTimeBucket.OLDER
            }
            buckets.getOrPut(bucket) { mutableListOf() }.add(s)
        }
        buckets
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .background(palette.drawerBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header: Brand text on left, Search & Close icons on right (exact Gemini drawer header)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = FontFamily.Default,
                    fontWeight = FontWeight.Normal,
                    fontSize = 22.sp
                ),
                color = palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
            AtomindIconButton(
                icon = Icons.Filled.Search,
                contentDescription = stringResource(R.string.action_search),
                onClick = { searchOpen = !searchOpen; if (!searchOpen) searchQuery = "" },
                size = 42.dp,
                iconSize = 22.dp,
                tint = palette.textPrimary
            )
            AtomindIconButton(
                icon = Icons.Filled.Close,
                contentDescription = stringResource(R.string.action_close),
                onClick = onCloseDrawer,
                size = 42.dp,
                iconSize = 22.dp,
                tint = palette.textPrimary
            )
        }

        // Inline expandable search bar (hidden by default so drawer matches Gemini's clean rhythm)
        AnimatedVisibility(visible = searchOpen || searchQuery.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = CircleShape,
                color = palette.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f).padding(vertical = 10.dp)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.drawer_search),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textTertiary
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth().focusRequester(searchFocus)
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        AtomindIconButton(
                            icon = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_clear_search),
                            onClick = { searchQuery = "" },
                            size = 32.dp,
                            iconSize = 16.dp,
                            tint = palette.textTertiary
                        )
                    }
                }
            }
        }

        // Conversation history list
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(
                            if (searchQuery.isBlank()) R.string.drawer_empty
                            else R.string.drawer_search_empty
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textTertiary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 22.dp)
                    )
                }
            } else {
                grouped.forEach { (bucket, list) ->
                    item(key = "hdr_${bucket.name}") {
                        Text(
                            text = stringResource(
                                when (bucket) {
                                    AuroraTimeBucket.TODAY -> R.string.drawer_group_today
                                    AuroraTimeBucket.YESTERDAY -> R.string.drawer_group_yesterday
                                    AuroraTimeBucket.WEEK -> R.string.drawer_group_week
                                    AuroraTimeBucket.OLDER -> R.string.drawer_group_older
                                }
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textTertiary,
                            modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 6.dp)
                        )
                    }
                    items(list, key = { it.id }, contentType = { "aurora_conv" }) { summary ->
                        AuroraDrawerConvRow(
                            summary = summary,
                            selected = summary.id == currentConversationId,
                            onClick = { onOpen(summary.id) },
                            onRename = { onRename(summary) },
                            onSystemPrompt = { onSystemPromptFor(summary) },
                            onDelete = { pendingDelete = summary },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }

        if (onTranslate != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 2.dp)
                    .height(42.dp)
                    .clip(CircleShape)
                    .clickable { tap(); onTranslate() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Translate,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.tr_page_title_suffix),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (onRpLibrary != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 2.dp)
                    .height(42.dp)
                    .clip(CircleShape)
                    .clickable { tap(); onRpLibrary() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoStories,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.rp_library_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Profile chip above the footer: local avatar + nickname, opens the dedicated profile page.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp)
                .height(48.dp)
                .clip(CircleShape)
                .background(palette.surface)
                .clickable { tap(); (onProfile ?: onSettings)() }
                .padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            UserAvatar(path = avatarPath, name = nickname, size = 36.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = nickname.trim().ifEmpty { stringResource(R.string.drawer_profile_fallback) },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.settings_profile_entry_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        // Footer mirroring Gemini drawer: [Settings circle] [Incognito pill]  ...  [Blue New Chat pill]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = palette.surface,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable { tap(); onSettings() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            val incBg = if (incognito) palette.accentSoft else palette.surface
            val incTint = if (incognito) palette.accent else palette.textPrimary
            Surface(
                shape = CircleShape,
                color = incBg,
                modifier = Modifier
                    .height(44.dp)
                    .clip(CircleShape)
                    .clickable { tap(); onToggleIncognito() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = incTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            if (incognito) R.string.drawer_incognito_on
                            else R.string.drawer_temp_chat
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = incTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 112.dp)
                    )
                }
            }

            if (incognito) {
                var incMenu by remember { mutableStateOf(false) }
                Box {
                    AtomindIconButton(
                        icon = Icons.Filled.MoreHoriz,
                        contentDescription = stringResource(R.string.edit_system_prompt_title),
                        onClick = { incMenu = true },
                        size = 36.dp,
                        iconSize = 18.dp,
                        tint = palette.accent
                    )
                    DropdownMenu(expanded = incMenu, onDismissRequest = { incMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit_system_prompt_title)) },
                            onClick = { incMenu = false; onSystemPromptIncognito() }
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // Primary blue pill CTA ('对话' / New Chat) matching Gemini's bottom-right drawer button
            Surface(
                shape = CircleShape,
                color = palette.accent,
                modifier = Modifier
                    .height(44.dp)
                    .clip(CircleShape)
                    .clickable { tap(); onNewChat() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    NewChatIcon(tint = palette.onAccent, size = 18.dp)
                    Text(
                        text = stringResource(R.string.action_new_chat),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = palette.onAccent,
                        maxLines = 1
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = palette.sheetBackground,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.drawer_delete_title), style = MaterialTheme.typography.titleMedium) },
            text = { Text(stringResource(R.string.drawer_delete_body), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { onDelete(target.id); pendingDelete = null }) {
                    Text(stringResource(R.string.action_confirm_delete), color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun AuroraDrawerConvRow(
    summary: ConversationSummary,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onSystemPrompt: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    var menu by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = if (selected) palette.surfaceSunken else Color.Transparent,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "auroraDrawerRowBg"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(bg)
            .clickable { tap(); onClick() }
            .padding(start = 14.dp, end = 4.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = summary.title.ifBlank { stringResource(R.string.chat_title_untitled) },
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
            ),
            color = if (selected) palette.textPrimary else palette.textPrimary.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box {
            AtomindIconButton(
                icon = Icons.Filled.MoreHoriz,
                contentDescription = stringResource(R.string.action_menu),
                onClick = { menu = true },
                size = 34.dp,
                iconSize = 18.dp,
                tint = if (selected) palette.textSecondary else palette.textTertiary
            )
            if (menu) {
                DropdownMenu(
                    expanded = true,
                    onDismissRequest = { menu = false },
                    containerColor = palette.sheetBackground
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename)) },
                        onClick = { menu = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_system_prompt_title)) },
                        onClick = { menu = false; onSystemPrompt() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete), color = palette.danger) },
                        onClick = { menu = false; onDelete() }
                    )
                }
            }
        }
    }
}
