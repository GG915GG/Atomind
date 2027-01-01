package com.atomind.chat.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import com.atomind.chat.data.model.ConversationSummary
import com.atomind.chat.ui.common.AtomindDivider
import com.atomind.chat.ui.common.AtomindIconButton
import com.atomind.chat.ui.common.AtomindSectionLabel
import com.atomind.chat.ui.common.LocalAtomSpinAlways
import com.atomind.chat.ui.common.NewChatIcon
import com.atomind.chat.ui.common.ThinkingAtomIcon
import com.atomind.chat.ui.common.UserAvatar
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.settings.AtomindSwitch
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private enum class TimeBucket { TODAY, YESTERDAY, WEEK, OLDER }

/**
 * Editorial side drawer inspired by the Claude & Gemini reference recordings:
 * - Serif brand mark header
 * - Built-in live conversation search field (with instant clear & auto-focus option)
 * - Date-grouped conversation history (Today / Yesterday / Previous 7 days / Earlier)
 * - Safe delete confirmation dialog
 * - Compact profile avatar footer with quick New Chat & Settings buttons + Incognito switch
 */
@Composable
internal fun AtomindDrawerContent(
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
    onTranslate: (() -> Unit)? = null,
    onRpLibrary: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val tap = rememberTapFeedback()
    var searchQuery by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ConversationSummary?>(null) }
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(focusSearchSignal) {
        if (focusSearchSignal > 0) {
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
        val buckets = linkedMapOf<TimeBucket, MutableList<ConversationSummary>>()
        for (s in filtered) {
            val date = Instant.ofEpochMilli(s.updatedAt.coerceAtLeast(0L)).atZone(zone).toLocalDate()
            val bucket = when {
                !date.isBefore(today) -> TimeBucket.TODAY
                date == yesterday -> TimeBucket.YESTERDAY
                !date.isBefore(weekAgo) -> TimeBucket.WEEK
                else -> TimeBucket.OLDER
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
        // Header: serif brand + atom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThinkingAtomIcon(
                thinking = LocalAtomSpinAlways.current,
                tint = palette.textPrimary,
                size = 24.dp,
                dotColor = palette.accent,
                nucleusColor = palette.accent,
                orbitGapColor = palette.drawerBackground
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }

        // Live conversation search bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            shape = SquircleShape.Capsule,
            color = palette.surface,
            border = BorderStroke(AtomindDimens.hairline, palette.border)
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
                            color = palette.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                AnimatedVisibility(
                    visible = searchQuery.isNotEmpty(),
                    enter = fadeIn(tween(140)),
                    exit = fadeOut(tween(110))
                ) {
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

        // Conversation list
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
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
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 22.dp)
                    )
                }
            } else {
                grouped.forEach { (bucket, list) ->
                    item(key = "hdr_${bucket.name}") {
                        AtomindSectionLabel(
                            text = stringResource(
                                when (bucket) {
                                    TimeBucket.TODAY -> R.string.drawer_group_today
                                    TimeBucket.YESTERDAY -> R.string.drawer_group_yesterday
                                    TimeBucket.WEEK -> R.string.drawer_group_week
                                    TimeBucket.OLDER -> R.string.drawer_group_older
                                }
                            ),
                            modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp)
                        )
                    }
                    items(list, key = { it.id }, contentType = { "conv" }) { summary ->
                        DrawerConvRow(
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

        AtomindDivider(Modifier.padding(horizontal = 14.dp))

        if (onTranslate != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp)
                    .clip(SquircleShape(14.dp))
                    .clickable { tap(); onTranslate() }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Translate,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(12.dp))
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
                    .padding(horizontal = 10.dp, vertical = 2.dp)
                    .clip(SquircleShape(14.dp))
                    .clickable { tap(); onRpLibrary() }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoStories,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(12.dp))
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

        // Incognito quick toggle row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .clip(SquircleShape(14.dp))
                .clickable { tap(); onToggleIncognito() }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = if (incognito) palette.accent else palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.drawer_temp_chat),
                style = MaterialTheme.typography.bodyMedium,
                color = if (incognito) palette.accent else palette.textPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (incognito) {
                var incMenu by remember { mutableStateOf(false) }
                Box {
                    AtomindIconButton(
                        icon = Icons.Filled.MoreHoriz,
                        contentDescription = stringResource(R.string.edit_system_prompt_title),
                        onClick = { incMenu = true },
                        size = 32.dp,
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
            AtomindSwitch(checked = incognito, onCheckedChange = { onToggleIncognito() })
        }

        // Footer matching Claude recording: Settings circular button + nickname badge + New Chat pill button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(SquircleShape.Capsule)
                    .clickable { tap(); (onProfile ?: onSettings)() }
                    .padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(path = avatarPath, name = nickname, size = 36.dp)
                Spacer(Modifier.width(10.dp))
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
                        color = palette.textTertiary
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Dedicated Settings button so the profile card can open the profile page directly
            // without losing the only route into Settings in the warm theme.
            Surface(
                shape = SquircleShape(14.dp),
                color = palette.surfaceElevated,
                border = BorderStroke(AtomindDimens.hairline, palette.border),
                modifier = Modifier
                    .size(44.dp)
                    .clip(SquircleShape(14.dp))
                    .clickable { tap(); onSettings() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Surface(
                shape = SquircleShape(14.dp),
                color = palette.surfaceElevated,
                border = BorderStroke(AtomindDimens.hairline, palette.border),
                modifier = Modifier
                    .size(44.dp)
                    .clip(SquircleShape(14.dp))
                    .clickable { tap(); onNewChat() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    NewChatIcon(tint = palette.textPrimary, size = 20.dp)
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
            shape = SquircleShape(AtomindDimens.sheetRadius),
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
private fun DrawerConvRow(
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
        targetValue = if (selected) palette.surfaceElevated else Color.Transparent,
        animationSpec = tween(AtomindMotion.QuickMs),
        label = "drawerRowBg"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(SquircleShape(14.dp))
            .background(bg)
            .clickable { tap(); onClick() }
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = summary.title.ifBlank { stringResource(R.string.chat_title_untitled) },
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                ),
                color = if (selected) palette.textPrimary else palette.textPrimary.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (summary.preview.isNotBlank()) {
                Text(
                    text = summary.preview,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box {
            AtomindIconButton(
                icon = Icons.Filled.MoreHoriz,
                contentDescription = stringResource(R.string.action_menu),
                onClick = { menu = true },
                size = 36.dp,
                iconSize = 18.dp,
                tint = palette.textTertiary
            )
            if (menu) {
                DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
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
