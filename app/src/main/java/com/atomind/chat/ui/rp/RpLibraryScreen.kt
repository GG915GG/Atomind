package com.atomind.chat.ui.rp

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import com.atomind.chat.ui.design.AtomindMotion
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.atomind.chat.R
import com.atomind.chat.data.model.ConversationSummary
import com.atomind.chat.data.rp.CharacterCard
import com.atomind.chat.data.rp.LoreEntry
import com.atomind.chat.data.rp.ParsedCard
import com.atomind.chat.data.rp.TavernCardParser
import com.atomind.chat.data.rp.WorldBook
import com.atomind.chat.ui.common.UserAvatar
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.settings.AtomindPage
import com.atomind.chat.ui.settings.AtomindSwitch
import com.atomind.chat.ui.settings.AtomindTextField
import com.atomind.chat.ui.settings.ChoiceChips
import com.atomind.chat.ui.settings.ConfirmDialog
import com.atomind.chat.ui.settings.PrimaryButton
import com.atomind.chat.ui.settings.SecondaryButton
import com.atomind.chat.ui.settings.SettingsCard
import com.atomind.chat.ui.settings.SettingsSectionLabel
import com.atomind.chat.ui.settings.TagPill
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Role-play library: SillyTavern character cards + world books (lorebooks).
 *
 * The screen owns the OpenDocument pickers, sniffs PNG/JSON bytes and parses them with
 * [TavernCardParser]; persistence is delegated to the callbacks so the ViewModel stays the single
 * owner of state. All edits (binding a world book, toggling entries, adding entries) go through
 * [onSaveCard] / [onSaveWorldBook].
 */
@Composable
fun RpLibraryScreen(
    cards: List<CharacterCard>,
    worldBooks: List<WorldBook>,
    rpSummaries: List<ConversationSummary> = emptyList(),
    onBack: () -> Unit,
    onStartChat: (CharacterCard) -> Unit,
    onOpenConversation: (String) -> Unit = {},
    onDeleteConversation: (String) -> Unit = {},
    onCardParsed: (ParsedCard, String) -> Unit,
    onWorldBookParsed: (WorldBook, String) -> Unit,
    onSaveCard: (CharacterCard) -> Unit,
    onDeleteCard: (CharacterCard) -> Unit,
    onSaveWorldBook: (WorldBook) -> Unit,
    onDeleteWorldBook: (WorldBook) -> Unit,
    initialTab: Int = 0
) {
    val context = LocalContext.current
    val palette = LocalAtomindPalette.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(initialTab.coerceIn(0, 1)) }
    var query by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var openBookId by remember { mutableStateOf<String?>(null) }
    var openCardChatsId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteCard by remember { mutableStateOf<CharacterCard?>(null) }
    var bindCardId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteBook by remember { mutableStateOf<WorldBook?>(null) }
    var showNewBook by remember { mutableStateOf(false) }

    val cardPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = displayNameOf(context, uri)
                    val bytes = readUriBytes(context, uri, 20 * 1024 * 1024)
                    name to TavernCardParser.parseFromBytes(bytes, name).getOrThrow()
                }
            }
            result.onSuccess { (name, parsed) ->
                onCardParsed(parsed, name)
                notice = context.getString(R.string.rp_import_success_card_fmt, parsed.card.name)
            }.onFailure { e ->
                notice = context.getString(R.string.rp_import_failed_fmt, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    val bookPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = displayNameOf(context, uri)
                    val text = String(readUriBytes(context, uri, 20 * 1024 * 1024), Charsets.UTF_8)
                    name to TavernCardParser.parseWorldBook(text, name).getOrThrow()
                }
            }
            result.onSuccess { (name, book) ->
                onWorldBookParsed(book, name)
                notice = context.getString(R.string.rp_import_success_book_fmt, book.name)
            }.onFailure { e ->
                notice = context.getString(R.string.rp_import_failed_fmt, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    val openBook = openBookId?.let { id -> worldBooks.firstOrNull { it.id == id } }
    val openCard = openCardChatsId?.let { id -> cards.firstOrNull { it.id == id } }
    AnimatedContent(
        targetState = when {
            openBook != null -> "book:${openBook.id}"
            openCard != null -> "card:${openCard.id}"
            else -> "list"
        },
        transitionSpec = {
            if (targetState != "list") AtomindMotion.forwardNavTransform()
            else AtomindMotion.backNavTransform()
        },
        label = "rp-library-detail"
    ) { targetKey ->
        val activeBook = if (targetKey.startsWith("book:")) worldBooks.firstOrNull { "book:${it.id}" == targetKey } else null
        val activeCard = if (targetKey.startsWith("card:")) cards.firstOrNull { "card:${it.id}" == targetKey } else null
        if (activeCard != null) {
            CharacterChatsPage(
                card = activeCard,
                chats = rpSummaries.filter { it.rpCardId == activeCard.id }.sortedByDescending { it.updatedAt },
                onBack = { openCardChatsId = null },
                onNewChat = { onStartChat(activeCard) },
                onOpenChat = { onOpenConversation(it) },
                onDeleteChat = { onDeleteConversation(it) }
            )
        } else if (activeBook != null) {
            WorldBookDetailPage(
                book = activeBook,
                onBack = { openBookId = null },
                onSave = onSaveWorldBook,
                onDelete = {
                    openBookId = null
                    onDeleteWorldBook(activeBook)
                }
            )
        } else {
    AtomindPage(title = stringResource(R.string.rp_library_title), onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ChoiceChips(
                options = listOf(
                    stringResource(R.string.rp_tab_cards),
                    stringResource(R.string.rp_tab_books)
                ),
                selectedIndex = tab,
                onSelect = { tab = it; notice = null },
                columns = 2
            )
            AnimatedVisibility(
                visible = notice != null,
                enter = expandVertically(tween(220, easing = AtomindMotion.EmphasizedDecelerate)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                notice?.let { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SquircleShape(AtomindDimens.cardRadius),
                    color = palette.accentSoft,
                    border = BorderStroke(AtomindDimens.hairline, palette.border)
                ) {
                    Text(
                        text = msg,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (fadeIn(tween(220, easing = AtomindMotion.EmphasizedDecelerate)) +
                            slideInHorizontally(tween(240, easing = AtomindMotion.EmphasizedDecelerate)) { if (forward) it / 8 else -it / 8 }) togetherWith
                            (fadeOut(tween(140)) +
                                slideOutHorizontally(tween(160)) { if (forward) -it / 10 else it / 10 })
                    },
                    label = "rp-tab-switch"
                ) { activeTab ->
                if (activeTab == 0) {
                    CardTab(
                        cards = cards,
                        worldBooks = worldBooks,
                        query = query,
                        onQueryChange = { query = it },
                        onImport = { cardPicker.launch(arrayOf("*/*")) },
                        onStartChat = { openCardChatsId = it.id },
                        onBind = { bindCardId = it.id },
                        onDelete = { pendingDeleteCard = it }
                    )
                } else {
                    BookTab(
                        books = worldBooks,
                        onImport = { bookPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        onNewBook = { showNewBook = true },
                        onOpen = { openBookId = it.id },
                        onDelete = { pendingDeleteBook = it }
                    )
                }
                }
            }
        }
    }
        }
    }

    bindCardId?.let { id ->
        val card = cards.firstOrNull { it.id == id }
        if (card != null) {
            BindWorldBookDialog(
                card = card,
                worldBooks = worldBooks,
                onBind = { bookId -> onSaveCard(card.copy(worldBookId = bookId)) },
                onDismiss = { bindCardId = null }
            )
        }
    }

    pendingDeleteCard?.let { card ->
        ConfirmDialog(
            title = stringResource(R.string.rp_delete_card_title),
            body = stringResource(R.string.rp_delete_card_body, card.name),
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                pendingDeleteCard = null
                onDeleteCard(card)
            },
            onDismiss = { pendingDeleteCard = null },
            destructive = true
        )
    }

    pendingDeleteBook?.let { book ->
        ConfirmDialog(
            title = stringResource(R.string.rp_delete_book_title),
            body = stringResource(R.string.rp_delete_book_body, book.name),
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                pendingDeleteBook = null
                onDeleteWorldBook(book)
            },
            onDismiss = { pendingDeleteBook = null },
            destructive = true
        )
    }

    if (showNewBook) {
        NewBookDialog(
            onDismiss = { showNewBook = false },
            onCreate = { name ->
                val book = WorldBook(id = UUID.randomUUID().toString(), name = name)
                onSaveWorldBook(book)
                showNewBook = false
                openBookId = book.id
            }
        )
    }
}

/* ------------------------------------------------------------------ card tab */

@Composable
private fun CardTab(
    cards: List<CharacterCard>,
    worldBooks: List<WorldBook>,
    query: String,
    onQueryChange: (String) -> Unit,
    onImport: () -> Unit,
    onStartChat: (CharacterCard) -> Unit,
    onBind: (CharacterCard) -> Unit,
    onDelete: (CharacterCard) -> Unit
) {
    val palette = LocalAtomindPalette.current
    val filtered = remember(cards, query) {
        val q = query.trim()
        if (q.isEmpty()) cards
        else cards.filter { c ->
            c.name.contains(q, ignoreCase = true) ||
                c.nickname.contains(q, ignoreCase = true) ||
                c.tags.any { it.contains(q, ignoreCase = true) } ||
                c.creator.contains(q, ignoreCase = true)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(text = stringResource(R.string.rp_import_card), onClick = onImport)
                AtomindTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.rp_search_cards_hint),
                            color = palette.textTertiary
                        )
                    },
                    singleLine = true
                )
            }
        }
        if (filtered.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.rp_empty_cards),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else {
            items(filtered, key = { it.id }) { card ->
                CardRow(
                    card = card,
                    worldBooks = worldBooks,
                    onStartChat = { onStartChat(card) },
                    onBind = { onBind(card) },
                    onDelete = { onDelete(card) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@Composable
private fun CardRow(
    card: CharacterCard,
    worldBooks: List<WorldBook>,
    onStartChat: () -> Unit,
    onBind: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtomindPalette.current
    val bound = worldBooks.firstOrNull { it.id == card.worldBookId }
    SettingsCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AtomindDimens.gutter, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            UserAvatar(path = card.avatarPath, name = card.name, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f).clickable(onClick = onBind),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = card.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (card.creator.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.rp_card_by_fmt, card.creator),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (card.tags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        card.tags.take(4).forEach { tag -> TagPill(text = tag) }
                    }
                }
                if (card.creatorNotes.isNotBlank()) {
                    Text(
                        text = card.creatorNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (bound != null) {
                        stringResource(R.string.rp_card_worldbook_bound_fmt, bound.name)
                    } else {
                        stringResource(R.string.rp_card_worldbook_none)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (bound != null) palette.accent else palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBind, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.MenuBook,
                            contentDescription = stringResource(R.string.rp_bind_worldbook),
                            tint = if (bound != null) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = palette.textTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                TextButton(
                    onClick = onStartChat,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.rp_start_chat),
                        color = palette.accent,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ world book tab */

@Composable
private fun BookTab(
    books: List<WorldBook>,
    onImport: () -> Unit,
    onNewBook: () -> Unit,
    onOpen: (WorldBook) -> Unit,
    onDelete: (WorldBook) -> Unit
) {
    val palette = LocalAtomindPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item(key = "header") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    text = stringResource(R.string.rp_import_book),
                    onClick = onImport,
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = stringResource(R.string.rp_new_book),
                    onClick = onNewBook,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (books.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.rp_empty_books),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else {
            items(books, key = { it.id }) { book ->
                SettingsCard(modifier = Modifier.animateItem().clickable { onOpen(book) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = AtomindDimens.gutter, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = book.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (book.description.isNotBlank()) {
                                Text(
                                    text = book.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = stringResource(R.string.rp_entries_count_fmt, book.entries.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary
                            )
                        }
                        IconButton(onClick = { onDelete(book) }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = palette.textTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldBookDetailPage(
    book: WorldBook,
    onBack: () -> Unit,
    onSave: (WorldBook) -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    var showAdd by remember { mutableStateOf(false) }
    var pendingDeleteEntry by remember { mutableStateOf<LoreEntry?>(null) }
    var confirmingBookDelete by remember { mutableStateOf(false) }

    AtomindPage(
        title = book.name,
        onBack = onBack,
        actions = {
            IconButton(onClick = { confirmingBookDelete = true }) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = palette.danger,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = AtomindDimens.gutter),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 32.dp)
        ) {
            item(key = "meta") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionLabel(book.name)
                    SettingsCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = AtomindDimens.gutter, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (book.description.isNotBlank()) {
                                Text(
                                    text = book.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Text(
                                text = stringResource(R.string.rp_book_scan_depth_fmt, book.scanDepth),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary
                            )
                            Text(
                                text = stringResource(R.string.rp_book_token_budget_fmt, book.tokenBudget),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary
                            )
                        }
                    }
                    SecondaryButton(text = stringResource(R.string.rp_add_entry), onClick = { showAdd = true })
                }
            }
            if (book.entries.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.rp_entries_empty),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                itemsIndexed(book.entries, key = { index, entry -> "${index}_${entry.id}" }) { _, entry ->
                    EntryCard(
                        entry = entry,
                        onToggleEnabled = { checked ->
                            onSave(book.copy(entries = book.entries.map { if (it.id == entry.id) it.copy(enabled = checked) else it }))
                        },
                        onToggleConstant = { checked ->
                            onSave(book.copy(entries = book.entries.map { if (it.id == entry.id) it.copy(constant = checked) else it }))
                        },
                        onDelete = { pendingDeleteEntry = entry }
                    )
                }
            }
        }
    }

    if (showAdd) {
        AddEntryDialog(
            onDismiss = { showAdd = false },
            onAdd = { entry ->
                onSave(book.copy(entries = book.entries + entry))
                showAdd = false
            },
            nextOrder = (book.entries.maxOfOrNull { it.insertionOrder } ?: 99) + 1
        )
    }

    pendingDeleteEntry?.let { entry ->
        ConfirmDialog(
            title = stringResource(R.string.rp_delete_entry_title),
            body = stringResource(R.string.rp_delete_entry_body),
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                pendingDeleteEntry = null
                onSave(book.copy(entries = book.entries.filterNot { it.id == entry.id }))
            },
            onDismiss = { pendingDeleteEntry = null },
            destructive = true
        )
    }

    if (confirmingBookDelete) {
        ConfirmDialog(
            title = stringResource(R.string.rp_delete_book_title),
            body = stringResource(R.string.rp_delete_book_body, book.name),
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                confirmingBookDelete = false
                onDelete()
            },
            onDismiss = { confirmingBookDelete = false },
            destructive = true
        )
    }
}

@Composable
private fun EntryCard(
    entry: LoreEntry,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleConstant: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    SettingsCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AtomindDimens.gutter, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val title = entry.name.ifBlank { entry.comment }
                        .ifBlank { entry.keys.firstOrNull().orEmpty() }
                        .ifBlank { entry.id }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.keys.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.rp_entry_keys_fmt, entry.keys.joinToString(", ")),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                AtomindSwitch(checked = entry.enabled, onCheckedChange = onToggleEnabled)
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = palette.danger,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (entry.content.isNotBlank()) {
                Text(
                    text = entry.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry.constant) {
                    TagPill(text = stringResource(R.string.rp_entry_constant))
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.rp_entry_constant_toggle),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                AtomindSwitch(checked = entry.constant, onCheckedChange = onToggleConstant)
            }
        }
    }
}

/* ------------------------------------------------------------------ dialogs */

@Composable
private fun BindWorldBookDialog(
    card: CharacterCard,
    worldBooks: List<WorldBook>,
    onBind: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = SquircleShape(AtomindDimens.sheetRadius),
            color = palette.sheetBackground,
            border = BorderStroke(AtomindDimens.hairline, palette.border)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.rp_bind_worldbook),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Text(
                    text = card.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val options = listOf(stringResource(R.string.rp_bind_none)) + worldBooks.map { it.name }
                val selectedIndex = if (card.worldBookId == null) 0 else {
                    (worldBooks.indexOfFirst { it.id == card.worldBookId } + 1).coerceAtLeast(0)
                }
                if (worldBooks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.rp_no_books_to_bind),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                } else {
                    ChoiceChips(
                        options = options,
                        selectedIndex = selectedIndex,
                        onSelect = { idx ->
                            onBind(if (idx <= 0) null else worldBooks[idx - 1].id)
                            onDismiss()
                        },
                        columns = 2
                    )
                }
                SecondaryButton(
                    text = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}


@Composable
private fun NewBookDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    val palette = LocalAtomindPalette.current
    var name by remember { mutableStateOf("") }
    val defaultName = stringResource(R.string.rp_new_book_default_name)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = SquircleShape(AtomindDimens.sheetRadius),
            color = palette.sheetBackground,
            border = BorderStroke(AtomindDimens.hairline, palette.border)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.rp_new_book),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                AtomindTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.rp_new_book_name_hint),
                            color = palette.textTertiary
                        )
                    },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryButton(
                        text = stringResource(R.string.action_save),
                        onClick = { onCreate(name.trim().ifEmpty { defaultName }) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddEntryDialog(
    onDismiss: () -> Unit,
    onAdd: (LoreEntry) -> Unit,
    nextOrder: Int
) {
    val palette = LocalAtomindPalette.current
    var name by remember { mutableStateOf("") }
    var keysText by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var constant by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = SquircleShape(AtomindDimens.sheetRadius),
            color = palette.sheetBackground,
            border = BorderStroke(AtomindDimens.hairline, palette.border)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.rp_add_entry),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                AtomindTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(text = stringResource(R.string.rp_entry_name_hint), color = palette.textTertiary)
                    },
                    singleLine = true
                )
                AtomindTextField(
                    value = keysText,
                    onValueChange = { keysText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(text = stringResource(R.string.rp_entry_keys_hint), color = palette.textTertiary)
                    },
                    singleLine = true
                )
                AtomindTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(text = stringResource(R.string.rp_entry_content_hint), color = palette.textTertiary)
                    },
                    singleLine = false,
                    minLines = 4,
                    maxLines = 8
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.rp_entry_constant_toggle),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                    AtomindSwitch(checked = constant, onCheckedChange = { constant = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryButton(
                        text = stringResource(R.string.action_save),
                        onClick = {
                            val keys = keysText.split(',', '，', '、', '\n')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                            onAdd(
                                LoreEntry(
                                    id = UUID.randomUUID().toString(),
                                    name = name.trim(),
                                    keys = keys,
                                    content = content.trim(),
                                    constant = constant,
                                    insertionOrder = nextOrder
                                )
                            )
                        },
                        enabled = content.isNotBlank() || keysText.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ uri helpers */

private fun displayNameOf(context: Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
    return queried?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: ""
}

private fun readUriBytes(context: Context, uri: Uri, maxBytes: Int): ByteArray {
    val stream = context.contentResolver.openInputStream(uri)
        ?: throw IllegalStateException("Cannot open file")
    stream.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw IllegalArgumentException("File too large")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}

/* ------------------------------------------------------------------ character chat list (WeChat-style) */

@Composable
private fun CharacterChatsPage(
    card: CharacterCard,
    chats: List<ConversationSummary>,
    onBack: () -> Unit,
    onNewChat: () -> Unit,
    onOpenChat: (String) -> Unit,
    onDeleteChat: (String) -> Unit
) {
    val palette = LocalAtomindPalette.current
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    AtomindPage(
        title = card.name,
        onBack = onBack
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = AtomindDimens.gutter),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 32.dp)
        ) {
            item(key = "new_chat") {
                PrimaryButton(
                    text = "新建与 ${card.name} 的对话",
                    onClick = onNewChat
                )
            }
            if (chats.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = "还没有和「${card.name}」的对话，点上方按钮开始第一场剧情吧",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                items(chats, key = { it.id }) { summary ->
                    val timeText = remember(summary.updatedAt) {
                        java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                            .format(java.util.Date(summary.updatedAt.coerceAtLeast(0L)))
                    }
                    SettingsCard(
                        modifier = Modifier
                            .animateItem()
                            .clickable { onOpenChat(summary.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(path = card.avatarPath, name = card.name, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = summary.title.ifBlank { card.name },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = timeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textTertiary
                                    )
                                }
                                Text(
                                    text = summary.preview.ifBlank { "点击继续对话" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { pendingDeleteId = summary.id },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteId?.let { id ->
        ConfirmDialog(
            title = "删除对话",
            body = "确定删除这段与「${card.name}」的对话吗？",
            confirmText = stringResource(R.string.action_delete),
            onConfirm = {
                pendingDeleteId = null
                onDeleteChat(id)
            },
            onDismiss = { pendingDeleteId = null },
            destructive = true
        )
    }
}
