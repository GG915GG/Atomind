package com.atomind.chat.ui.chat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.net.Uri
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.atomind.chat.R
import com.atomind.chat.data.model.ChatMessage
import com.atomind.chat.data.model.ConversationSummary
import com.atomind.chat.data.model.Role
import com.atomind.chat.ui.common.AutoSpeakIcon
import com.atomind.chat.ui.common.LocalAtomSpinAlways
import com.atomind.chat.ui.common.MenuLinesIcon
import com.atomind.chat.ui.common.NewChatIcon
import com.atomind.chat.ui.common.ThinkingAtomIcon
import com.atomind.chat.ui.common.rememberTapFeedback
import com.atomind.chat.ui.design.AmbientAtmosphereBackground
import com.atomind.chat.ui.design.AtomindCirclePressIndication
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.GlassBackdropHost
import com.atomind.chat.ui.design.GreetingPool
import com.atomind.chat.ui.design.LiquidGlassSurface
import com.atomind.chat.ui.design.SquircleShape
import com.atomind.chat.ui.design.defaultPillGlassStyle
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.LocalDesignStyle
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel
import com.atomind.chat.vm.limitTitleHalfWidth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Rebuilt main ChatScreen with:
 * - Sibling GlassBackdropHost so top circular pills, scroll-to-bottom button, composer, and
 *   model menu refract the LIVE scrolled transcript & ambient glow behind them without recursion.
 * - Interruptible custom side drawer that smoothly scales & offsets the main canvas (Claude feel).
 * - Dual-style greeting hero with bundled Noto Serif SC + upgraded single-clock brand atom.
 * - Zero hard cuts across empty/chat, keyboard lift, scroll-to-bottom, model picker, and search.
 */
@Composable
fun ChatScreen(vm: AppViewModel, state: AppUiState) {
    val palette = LocalAtomindPalette.current
    val style = LocalDesignStyle.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val tap = rememberTapFeedback()
    val snackbar = remember { SnackbarHostState() }

    val conversation = state.conversation
    val emptyChat = conversation?.messages.isNullOrEmpty()
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeVisible = imeBottomPx > with(density) { 48.dp.roundToPx() }
    val defaultPanelHeightPx = with(density) { 336.dp.roundToPx() }
    var lastImeHeightPx by remember { mutableIntStateOf(defaultPanelHeightPx) }
    LaunchedEffect(imeBottomPx) {
        if (imeBottomPx > with(density) { 140.dp.roundToPx() }) {
            lastImeHeightPx = imeBottomPx
        }
    }

    val composerUi = ComposerUiState(
        pending = state.pending,
        generating = state.generating,
        canSend = state.canSend,
        currentModel = state.currentModel,
        effortId = state.conversation?.effortId,
        webSearch = state.conversation?.webSearch == true,
        hasProviders = state.settings.providers.isNotEmpty(),
        hasConversation = state.conversation != null,
        sendOnEnter = state.settings.sendOnEnter,
        incognito = state.settings.incognito
    )

    var modelMenuOpen by remember { mutableStateOf(false) }
    var showSummary by remember { mutableStateOf(false) }
    var menuLevel by remember { mutableIntStateOf(0) }
    var modelQuery by remember { mutableStateOf("") }
    var composerTopPx by remember { mutableIntStateOf(0) }
    var composerHeightPx by remember { mutableIntStateOf(0) }
    var lastAttachOutsideRawX by remember { mutableStateOf(0f) }
    var lastAttachOutsideRawY by remember { mutableStateOf(0f) }
    var attachBtnLeftPx by remember { mutableStateOf(0f) }
    var attachBtnRightPx by remember { mutableStateOf(0f) }
    var attachBtnTopPx by remember { mutableStateOf(0f) }
    var attachBtnBottomPx by remember { mutableStateOf(0f) }
    var showOptions by remember { mutableStateOf(false) }
    var showAttach by remember { mutableStateOf(false) }
    var warmAttachBelowComposer by remember { mutableStateOf(false) }
    var showInlineGallery by remember { mutableStateOf(false) }
    var galleryReloadKey by remember { mutableIntStateOf(0) }
    var composerFocused by remember { mutableStateOf(false) }
    val panelOpen = warmAttachBelowComposer || showInlineGallery
    // Single source of truth for the IME-slot height measured from the window bottom.
    // Consuming navigationBars insets inside liftModifier guarantees LiquidComposer's own
    // navigationBarsPadding() is never double-counted, and lifting to panelSlotHeightDp
    // matches the IME-up baseline pixel-for-pixel so the composer card never drops or gets
    // clipped by InlineMediaPicker's top bar (leaving the composer's 22dp/20dp bottom pad clear).
    val panelSlotHeightDp = with(density) { lastImeHeightPx.toDp() }.coerceAtLeast(312.dp)
    val animatedHeldBottomDp by animateDpAsState(
        targetValue = if (panelOpen) panelSlotHeightDp else 0.dp,
        animationSpec = AtomindMotion.spatialFast(),
        label = "panelLiftBottom"
    )
    val liftBottomDp = maxOf(with(density) { imeBottomPx.toDp() }, animatedHeldBottomDp)
    val liftModifier = if (panelOpen || animatedHeldBottomDp > 0.dp) {
        Modifier
            .padding(bottom = liftBottomDp)
            .consumeWindowInsets(WindowInsets.navigationBars)
    } else {
        Modifier.imePadding()
    }
    val closeAttachAll: () -> Unit = {
        showAttach = false
        warmAttachBelowComposer = false
    }
    // Track the exact time & screen coords of an ACTION_OUTSIDE dismissal so ONLY the tail-end
    // ACTION_UP of a tap *on the `+` button itself* is swallowed. Tapping empty chat space to
    // dismiss and then immediately tapping `+` again opens the menu on the very first try.
    var lastAttachOutsideDismissMs by remember { mutableStateOf(0L) }
    val dismissAttachFromOutside: (Float, Float) -> Unit = { rawX, rawY ->
        lastAttachOutsideDismissMs = android.os.SystemClock.uptimeMillis()
        lastAttachOutsideRawX = rawX
        lastAttachOutsideRawY = rawY
        closeAttachAll()
    }
    // Check whether an ACTION_OUTSIDE touch fell on the `+` button (expanded slightly for touch slop).
    val outsideWasOnAttachButton: () -> Boolean = {
        val slop = with(density) { 12.dp.toPx() }
        val winHeight = (composerTopPx + composerHeightPx).toFloat()
        // Fallback to bottom-left corner of composer if coords aren't measured yet.
        if (attachBtnRightPx > attachBtnLeftPx) {
            lastAttachOutsideRawX in (attachBtnLeftPx - slop)..(attachBtnRightPx + slop) &&
                lastAttachOutsideRawY in (attachBtnTopPx - slop)..(attachBtnBottomPx + slop)
        } else {
            val btnMaxX = with(density) { 78.dp.toPx() }
            val btnMinY = composerTopPx.toFloat()
            lastAttachOutsideRawX in 0f..btnMaxX && lastAttachOutsideRawY in btnMinY..winHeight
        }
    }
    val openWarmAttach: () -> Unit = {
        val now = android.os.SystemClock.uptimeMillis()
        if (style == DesignStyle.AURORA) {
            showInlineGallery = false
            warmAttachBelowComposer = false
            showAttach = true
        } else if (showAttach) {
            closeAttachAll()
        } else if (now - lastAttachOutsideDismissMs in 0L..450L && outsideWasOnAttachButton()) {
            // Swallow the tail-end ACTION_UP of the very tap on `+` that just dismissed the menu.
            lastAttachOutsideDismissMs = 0L
        } else {
            lastAttachOutsideDismissMs = 0L
            showInlineGallery = false
            // Keep focus and the soft keyboard completely untouched when opening the attach menu.
            // (Only entering InlineMediaPicker hides the IME.) On Android, when IME is visible,
            // the menu drops downward from the composer's `+` row using the live IME slot height.
            warmAttachBelowComposer = imeVisible
            showAttach = true
        }
    }
    var editing by remember { mutableStateOf<ChatMessage?>(null) }
    var renaming by remember { mutableStateOf<ConversationSummary?>(null) }
    // Source text of the message currently open in TranslationSheet; null = sheet closed.
    var translatingText by remember { mutableStateOf<String?>(null) }
    var focusSearchSignal by remember { mutableIntStateOf(0) }
    // Opens the translation sheet only when there is something to translate and a model to ask.
    val openTranslation: (String) -> Unit = { raw ->
        val source = raw.trim()
        when {
            source.isEmpty() -> scope.launch {
                snackbar.showSnackbar(context.getString(R.string.translate_error_no_text))
            }
            state.conversationProvider == null -> scope.launch {
                snackbar.showSnackbar(context.getString(R.string.error_no_provider))
            }
            state.currentModel == null -> scope.launch {
                snackbar.showSnackbar(context.getString(R.string.error_no_model))
            }
            else -> translatingText = source
        }
    }

    // Per-conversation drafts survive drawer switches & Settings round-trips; incognito stays memory-only.
    val draftKey = conversation?.id.orEmpty()
    var draft by remember(draftKey, state.settings.incognito) {
        mutableStateOf(if (state.settings.incognito) "" else vm.getDraft(draftKey))
    }
    val setDraft: (String) -> Unit = { text ->
        draft = text
        if (!state.settings.incognito) vm.setDraft(draftKey, text)
    }
    LaunchedEffect(state.settings.incognito) {
        if (state.settings.incognito) {
            vm.clearDrafts()
            draft = ""
        }
    }

    // Custom interruptible drawer progress: 0 = closed, 1 = open
    val drawerProgress = remember { Animatable(0f) }
    val drawerOpen by remember { derivedStateOf { drawerProgress.value > 0.02f } }
    fun openDrawer(focusSearch: Boolean = false) {
        focus.clearFocus()
        if (focusSearch) focusSearchSignal++
        scope.launch {
            drawerProgress.animateTo(1f, AtomindMotion.gestureSettle())
        }
    }
    fun closeDrawer() {
        scope.launch {
            drawerProgress.animateTo(0f, AtomindMotion.spatialDefault())
        }
    }

    BackHandler(enabled = drawerOpen || modelMenuOpen || showInlineGallery || (showAttach && style != DesignStyle.AURORA)) {
        when {
            showInlineGallery -> showInlineGallery = false
            showAttach && style != DesignStyle.AURORA -> closeAttachAll()
            modelMenuOpen -> modelMenuOpen = false
            drawerOpen -> closeDrawer()
        }
    }

    // Stable greeting seed per empty session visit
    var greetingSeed by remember { mutableIntStateOf(abs(System.nanoTime().toInt())) }
    LaunchedEffect(conversation?.id, emptyChat, style) {
        if (emptyChat) greetingSeed = abs((System.nanoTime() xor (conversation?.id?.hashCode() ?: 0).toLong()).toInt())
    }
    val greetingText = remember(style, state.settings.userNickname, greetingSeed, state.settings.language) {
        val locale = if (state.settings.language.isBlank()) Locale.getDefault()
        else Locale.forLanguageTag(state.settings.language)
        GreetingPool.pick(style = style, nickname = state.settings.userNickname, seed = greetingSeed, locale = locale)
    }

    LaunchedEffect(state.toast) {
        val message = state.toast ?: return@LaunchedEffect
        vm.consumeToast()
        snackbar.showSnackbar(message)
    }

    // --- media pickers & permissions ---
    val photoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(8)
    ) { uris: List<Uri> ->
        uris.forEachIndexed { index, uri ->
            val mime = context.contentResolver.getType(uri).orEmpty()
            val displayName = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                    }
            }.getOrNull()?.takeIf { it.isNotBlank() }
            val isVideo = mime.startsWith("video/") ||
                displayName?.substringAfterLast('.', "")?.lowercase()
                    ?.let { it in setOf("mp4", "mov", "mkv", "webm", "avi", "m4v", "3gp") } == true
            if (isVideo) {
                vm.addVideo(uri, displayName ?: "video_${System.currentTimeMillis()}_$index.mp4")
            } else {
                vm.addImage(uri, displayName ?: "image_${System.currentTimeMillis()}_$index")
            }
        }
    }
    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                    }
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?: "file"
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            vm.addDocument(uri, name, mime)
        }
    }
    val videoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                    }
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "video_${'$'}{System.currentTimeMillis()}.mp4"
            vm.addVideo(uri, name)
        }
    }
    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        // kept intact below
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                    }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "audio"
            val mime = context.contentResolver.getType(uri) ?: "audio/*"
            vm.addAudio(uri, name, mime)
        }
    }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        if (hasInlineGalleryPermission(context)) {
            galleryReloadKey++
            showAttach = false
            warmAttachBelowComposer = false
            focus.clearFocus()
            keyboardController?.hide()
            showInlineGallery = true
        } else {
            closeAttachAll()
            photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        }
    }
    val openGallery: () -> Unit = {
        if (hasInlineGalleryPermission(context)) {
            galleryReloadKey++
            showAttach = false
            warmAttachBelowComposer = false
            focus.clearFocus()
            keyboardController?.hide()
            showInlineGallery = true
        } else {
            mediaPermissionLauncher.launch(mediaPermissionsToRequest())
        }
    }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraAction by remember { mutableStateOf<String?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) vm.addImage(uri, "photo_${System.currentTimeMillis()}.jpg")
        pendingCameraUri = null
    }
    val captureVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CaptureVideo()
    ) { success ->
        val uri = pendingVideoUri
        if (success && uri != null) vm.addVideo(uri, "video_${System.currentTimeMillis()}.mp4")
        pendingVideoUri = null
    }
    fun startPhotoCapture() {
        val file = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }
    fun startVideoCapture() {
        val file = File(context.cacheDir, "video_${System.currentTimeMillis()}.mp4")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingVideoUri = uri
        captureVideoLauncher.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingCameraAction
        pendingCameraAction = null
        if (!granted) {
            vm.toast(context.getString(R.string.error_camera_denied))
        } else if (pending == "video") {
            startVideoCapture()
        } else if (pending == "photo") {
            startPhotoCapture()
        }
    }

    fun launchCameraPhoto() {
        val hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            pendingCameraAction = "photo"
            cameraPermission.launch(Manifest.permission.CAMERA)
            return
        }
        startPhotoCapture()
    }

    fun launchCameraVideo() {
        val hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            pendingCameraAction = "video"
            cameraPermission.launch(Manifest.permission.CAMERA)
            return
        }
        startVideoCapture()
    }

    fun launchCamera() {
        launchCameraPhoto()
    }

    val recordPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.startVoiceRecording() else vm.toast(context.getString(R.string.voice_error))
    }

    fun toggleVoice() {
        if (state.recording) {
            vm.stopVoiceAndTranscribe()
            return
        }
        val has = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!has) recordPermission.launch(Manifest.permission.RECORD_AUDIO)
        else vm.startVoiceRecording()
    }

    fun sendDraft() {
        val text = draft.trim()
        if (text.isEmpty() && state.pending.isEmpty()) return
        val isCommand = text.equals("/compact", ignoreCase = true) || text.equals("/reset", ignoreCase = true)
        if (!state.canSend && !isCommand) {
            vm.toast(
                context.getString(
                    if (state.settings.providers.isEmpty()) R.string.error_no_provider
                    else R.string.error_no_model
                )
            )
            return
        }
        vm.send(text)
        setDraft("")
        focus.clearFocus()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(palette.background)) {
        val isAuroraTheme = style == DesignStyle.AURORA
        // Gemini drawer fills the full screen width; WARM retains the 84% editorial drawer.
        val drawerWidthPx = with(density) {
            if (isAuroraTheme) maxWidth.toPx() else (maxWidth * 0.84f).coerceAtMost(336.dp).toPx()
        }.coerceAtLeast(1f)
        val dragState = rememberDraggableState { delta ->
            val next = (drawerProgress.value + delta / drawerWidthPx).coerceIn(0f, 1f)
            scope.launch { drawerProgress.snapTo(next) }
        }

        // --- Main chat canvas (bottom layer): stays full-bleed with only a whisper of parallax ---
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = if (isAuroraTheme) 0f else drawerProgress.value * 28.dp.toPx()
                }
        ) {
            val messages = conversation?.messages.orEmpty().filter { !it.internal }
            val listState = rememberLazyListState()
            val autoFollow = remember { mutableStateOf(true) }
            val showScrollBottom by remember {
                derivedStateOf { messages.isNotEmpty() && listState.canScrollForward }
            }
            val lastAssistantId = messages.lastOrNull { it.role == Role.ASSISTANT }?.id
            val compaction = state.conversation?.compaction
            // The folded boundary can point at an internal (hidden) tool turn; anchor the banner
            // to the first visible message at or after that boundary so it is never invisible.
            val bannerAnchorId = remember(conversation?.messages, compaction?.throughMessageId) {
                val through = compaction?.throughMessageId?.takeIf { it.isNotBlank() }
                if (through == null) null else {
                    val all = conversation?.messages.orEmpty()
                    val boundary = all.indexOfFirst { it.id == through }
                    if (boundary < 0) null else
                        all.drop(boundary).firstOrNull { !it.internal }?.id
                            ?: all.take(boundary).lastOrNull { !it.internal }?.id
                }
            }
            val generating = state.generating
            val streamingMessageId = state.streamingMessageId
            val expandedReasoning = state.expandedReasoning
            val showUsage = state.settings.showTokenUsage
            val showReasoning = state.settings.showReasoning
            val searchStatus = state.searchStatus
            val agentStatus = state.agentStatus
            val readAloud = state.settings.readAloud
            val ttsPlayingId = state.ttsPlayingId
            val ttsLoadingId = state.ttsLoadingId
            val composerHeightDp = with(density) {
                composerHeightPx.coerceAtLeast(with(density) { 86.dp.roundToPx() }).toDp()
            }

            LaunchedEffect(listState) {
                snapshotFlow { listState.isScrollInProgress to listState.lastScrolledBackward }
                    .collect { (dragging, backward) ->
                        if (dragging) {
                            if (backward) autoFollow.value = false
                        } else {
                            autoFollow.value = !listState.canScrollForward
                        }
                    }
            }
            LaunchedEffect(conversation?.id) {
                autoFollow.value = true
                if (messages.isNotEmpty()) {
                    snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it >= messages.size }
                    listState.scrollToItem(messages.lastIndex, scrollOffset = 100_000)
                }
            }
            var lastViewportEnd by remember { mutableIntStateOf(0) }
            LaunchedEffect(listState) {
                snapshotFlow { listState.layoutInfo.viewportEndOffset }
                    .collect { end ->
                        val previous = lastViewportEnd
                        lastViewportEnd = end
                        if (previous > 0 && end != previous && autoFollow.value) {
                            listState.scrollBy((previous - end).toFloat())
                        }
                    }
            }
            // Pixel-delta streaming tail follow using scrollBy() instead of scrollToItem(..., 100_000).
            // Calling scrollToItem with an arbitrary huge offset forces a full layout pass and
            // overshoots/snaps the viewport on every bucket tick (causing visible flicker during streaming).
            LaunchedEffect(state.generating) {
                if (!state.generating) return@LaunchedEffect
                snapshotFlow {
                    val info = listState.layoutInfo
                    val last = info.visibleItemsInfo.lastOrNull()
                    Triple(last?.index ?: -1, (last?.offset ?: 0) + (last?.size ?: 0), info.viewportEndOffset - info.afterContentPadding)
                }.collect { (lastVisibleIdx, lastBottom, viewportBottom) ->
                    if (!autoFollow.value || listState.isScrollInProgress) return@collect
                    val lastIdx = messages.lastIndex
                    if (lastIdx < 0) return@collect
                    if (lastVisibleIdx == lastIdx) {
                        val delta = lastBottom - viewportBottom
                        if (delta > 1) listState.scrollBy(delta.toFloat())
                    } else if (lastVisibleIdx in 0 until lastIdx) {
                        listState.scrollToItem(lastIdx, scrollOffset = 100_000)
                    }
                }
            }

            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = {
                        SnackbarHost(
                            hostState = snackbar,
                            modifier = liftModifier.padding(bottom = composerHeightDp + 6.dp)
                        )
                },
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { _ ->
                // Sibling GlassBackdropHost: backdrop contains ambient glow + transcript ONLY;
                // overlays contain floating top pills, scroll-to-bottom button, composer, and menus.
                GlassBackdropHost(
                    modifier = Modifier.fillMaxSize(),
                    backdrop = {
                        Box(Modifier.fillMaxSize()) {
                            AmbientAtmosphereBackground(
                                thinking = generating || state.recording || state.transcribing,
                                hasMessages = messages.isNotEmpty(),
                                modifier = if (isAuroraTheme) Modifier.fillMaxSize().imePadding() else Modifier.fillMaxSize()
                            )
                            // Smooth transition between Editorial Empty Hero and Live Transcript
                            AnimatedContent(
                                targetState = messages.isEmpty(),
                                transitionSpec = {
                                    (fadeIn(tween(260, easing = AtomindMotion.EmphasizedDecelerate)) +
                                        scaleIn(tween(280, easing = AtomindMotion.EmphasizedDecelerate), initialScale = 0.98f))
                                        .togetherWith(fadeOut(tween(150, easing = AtomindMotion.EmphasizedAccelerate)))
                                },
                                label = "emptyToTranscript"
                            ) { isEmpty ->
                                if (isEmpty) {
                                    Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(liftModifier)
                                                .padding(bottom = if (isAuroraTheme) 100.dp else 120.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isAuroraTheme) {
                                            AuroraEmptyHomeHero(
                                                greetingText = greetingText,
                                                thinking = generating || state.recording,
                                                incognito = state.settings.incognito
                                            )
                                        } else {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(horizontal = 36.dp)
                                            ) {
                                                ThinkingAtomIcon(
                                                    thinking = generating || state.recording || LocalAtomSpinAlways.current,
                                                    hero = true,
                                                    tint = palette.textPrimary,
                                                    size = 54.dp,
                                                    dotColor = palette.accent,
                                                    nucleusColor = palette.accent,
                                                    orbitGapColor = palette.background
                                                )
                                                Spacer(Modifier.height(18.dp))
                                                AnimatedContent(
                                                    targetState = greetingText,
                                                    transitionSpec = {
                                                        fadeIn(tween(320, easing = AtomindMotion.EmphasizedDecelerate))
                                                            .togetherWith(fadeOut(tween(180)))
                                                    },
                                                    label = "greetingFade"
                                                ) { text ->
                                                    Text(
                                                        text = text,
                                                        style = MaterialTheme.typography.headlineSmall.copy(
                                                            fontFamily = FontFamily.Default,
                                                            fontWeight = FontWeight.Normal,
                                                            fontSize = 26.sp,
                                                            lineHeight = 34.sp,
                                                            letterSpacing = (-0.2).sp
                                                        ),
                                                        color = palette.textPrimary,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                                if (state.settings.incognito) {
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
                                    }
                                } else {
                                        LazyColumn(
                                            state = listState,
                                            modifier = Modifier.fillMaxSize().then(liftModifier),
                                        contentPadding = PaddingValues(
                                            start = AtomindDimens.gutter,
                                            end = AtomindDimens.gutter,
                                            top = if (isAuroraTheme) 96.dp else 118.dp,
                                            bottom = composerHeightDp + 28.dp
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(20.dp)
                                    ) {
                                        if (compaction != null && bannerAnchorId == null) {
                                            item(key = "compaction-banner-top") {
                                                CompactedBanner(
                                                    count = compaction.covered,
                                                    tokens = compaction.tokensBefore,
                                                    tokensAfter = compaction.tokensAfter,
                                                    onClick = { showSummary = true }
                                                )
                                            }
                                        }
                                        items(messages, key = { it.id }, contentType = { it.role }) { message ->
                                            if (compaction != null && bannerAnchorId == message.id) {
                                                CompactedBanner(
                                                    count = compaction.covered,
                                                    tokens = compaction.tokensBefore,
                                                    tokensAfter = compaction.tokensAfter,
                                                    onClick = { showSummary = true }
                                                )
                                            }
                                            val cbEdit = remember(message) { { editing = message } }
                                            val cbCopy = remember(message) { { vm.copyToClipboard(message.text) } }
                                            val cbRegenerate = remember(message) { { vm.regenerateMessage(message.id) } }
                                            val cbSwitchVariant = remember(message) { { index: Int -> vm.switchVariant(message.id, index) } }
                                            val cbRewind = remember(message) { { vm.rewindFrom(message.id) } }
                                            val cbDelete = remember(message) { { vm.deleteMessage(message.id) } }
                                            val cbRestore = remember(message) { { vm.restoreMessage(message.id) } }
                                            val cbSpeak = remember(message) { { vm.speakMessageTts(message.id, message.text) } }
                                            val cbTranslate: () -> Unit = { openTranslation(message.text) }
                                            val cbToggleReasoning = remember(message.id) { { vm.toggleReasoningExpanded(message.id) } }
                                            Box {
                                                val isStreaming = generating && message.id == streamingMessageId
                                                val liveState = vm.liveReply.collectAsState()
                                                val displayMessage = if (isStreaming) {
                                                    val live = liveState.value
                                                    if (live.messageId == message.id) {
                                                        message.copy(text = live.text, reasoning = live.reasoning)
                                                    } else message
                                                } else message
                                                MessageRow(
                                                    message = displayMessage,
                                                    isLastAssistant = message.id == lastAssistantId && !generating,
                                                    isThinking = isStreaming,
                                                    hideActions = isStreaming,
                                                    showUsage = showUsage,
                                                    showReasoning = showReasoning,
                                                    reasoningExpanded = message.id in expandedReasoning,
                                                    onToggleReasoning = cbToggleReasoning,
                                                    onEdit = cbEdit,
                                                    onCopy = cbCopy,
                                                    onRegenerate = cbRegenerate,
                                                    onSwitchVariant = cbSwitchVariant,
                                                    onToggleExcluded = cbRewind,
                                                    onDelete = cbDelete,
                                                    onRestore = cbRestore,
                                                    onSpeak = cbSpeak,
                                                    onTranslate = cbTranslate,
                                                    showTts = readAloud,
                                                    ttsSpeaking = ttsPlayingId == message.id,
                                                    ttsLoading = ttsLoadingId == message.id,
                                                    liveSearch = agentStatus ?: searchStatus
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    overlays = {
                        if (isAuroraTheme) {
                            // Translucent top veil: ~88% under status bar, ~75% across model title,
                            // softening to ~52% just beneath the bar and feathering cleanly to transparent.
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(118.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            0f to palette.background.copy(alpha = 0.90f),
                                            0.32f to palette.background.copy(alpha = 0.82f),
                                            0.58f to palette.background.copy(alpha = 0.74f),
                                            0.78f to palette.background.copy(alpha = 0.44f),
                                            1f to Color.Transparent
                                        )
                                    )
                            )
                        }

                        if (isAuroraTheme) {
                            // Pure Gemini flat top header: left menu + model switcher, right actions
                            AuroraTopBar(
                                emptyChat = emptyChat,
                                currentModel = state.currentModel,
                                effortId = state.conversation?.effortId,
                                modelMenuOpen = modelMenuOpen,
                                incognito = state.settings.incognito,
                                readAloud = readAloud,
                                autoSpeak = state.settings.autoSpeak,
                                webSearch = state.conversation?.webSearch == true,
                                onOpenDrawer = { openDrawer(focusSearch = false) },
                                onToggleModelMenu = {
                                    menuLevel = 0
                                    modelMenuOpen = !modelMenuOpen
                                },
                                onToggleIncognito = { vm.toggleIncognito() },
                                onNewChat = { vm.newConversation() },
                                onOpenOptions = { showOptions = true },
                                onToggleAutoSpeak = { vm.setAutoSpeak(!state.settings.autoSpeak) },
                                onToggleSearch = { vm.setWebSearch(!(state.conversation?.webSearch ?: false)) },
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        } else {
                            // 1:1 Claude Android top bar: flat matte gray circle & joined pill (NO liquid glass!),
                            // Search dropped and replaced directly with redesigned Read-Aloud icon.
                            val headerBarBg = if (palette.isDark) Color(0xFF0B0B0B) else palette.surface
                            val headerChromeBg = if (palette.isDark) Color(0xFF2F2F2F) else palette.surfaceElevated
                            val headerDivider = if (palette.isDark) Color(0xFF1A1A1A) else palette.border
                            val autoSpeak = state.settings.autoSpeak
                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(headerBarBg)
                                        .statusBarsPadding()
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FlatHeaderCircleButton(
                                        background = headerChromeBg,
                                        contentDescription = stringResource(R.string.action_open_drawer),
                                        onClick = { openDrawer(focusSearch = false) }
                                    ) {
                                        MenuLinesIcon(tint = palette.textPrimary, size = 20.dp)
                                    }

                                    Spacer(Modifier.width(12.dp))

                                    // Plain left-aligned conversation title (matches Claude screenshot 3)
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = !emptyChat,
                                            enter = fadeIn(tween(180)),
                                            exit = fadeOut(tween(120))
                                        ) {
                                            val title = limitTitleHalfWidth(
                                                conversation?.title?.takeIf { it.isNotBlank() }
                                                    ?: stringResource(R.string.chat_title_untitled),
                                                20
                                            )
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable { tap(); showOptions = true }
                                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                            )
                                        }
                                    }

                                    Spacer(Modifier.width(10.dp))

                                    // Joined matte gray action pill: empty = [ReadAloud | Incognito], chat = [ReadAloud | NewChat | More]
                                    Row(
                                        modifier = Modifier
                                            .height(42.dp)
                                            .clip(CircleShape)
                                            .background(headerChromeBg),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FlatHeaderSegmentButton(
                                            contentDescription = stringResource(
                                                if (autoSpeak) R.string.chat_auto_speak_on else R.string.chat_auto_speak_off
                                            ),
                                            onClick = { vm.setAutoSpeak(!autoSpeak) }
                                        ) {
                                            AutoSpeakIcon(
                                                enabled = autoSpeak,
                                                tint = if (autoSpeak) palette.accent else palette.textPrimary,
                                                size = 20.dp
                                            )
                                        }
                                        Box(
                                            Modifier
                                                .width(1.dp)
                                                .height(22.dp)
                                                .background(headerDivider)
                                        )
                                        if (emptyChat) {
                                            FlatHeaderSegmentButton(
                                                contentDescription = stringResource(R.string.drawer_temp_chat),
                                                onClick = { vm.toggleIncognito() }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = null,
                                                    tint = if (state.settings.incognito) palette.accent else palette.textPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else {
                                            FlatHeaderSegmentButton(
                                                contentDescription = stringResource(R.string.action_new_chat),
                                                onClick = { vm.newConversation() }
                                            ) {
                                                NewChatIcon(tint = palette.textPrimary, size = 19.dp)
                                            }
                                            if (state.settings.showCompactButton && !emptyChat) {
                                                Box(
                                                    Modifier
                                                        .width(1.dp)
                                                        .height(22.dp)
                                                        .background(headerDivider)
                                                )
                                                FlatHeaderSegmentButton(
                                                    contentDescription = "压缩长对话",
                                                    onClick = { vm.triggerManualCompact() }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Compress,
                                                        contentDescription = null,
                                                        tint = palette.textPrimary,
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                            }
                                            Box(
                                                Modifier
                                                    .width(1.dp)
                                                    .height(22.dp)
                                                    .background(headerDivider)
                                            )
                                            FlatHeaderSegmentButton(
                                                contentDescription = stringResource(R.string.chat_conversation_settings),
                                                onClick = { showOptions = true }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.MoreVert,
                                                    contentDescription = null,
                                                    tint = palette.textPrimary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                }
                                // Hollow center: only the two concave corner fillets are painted in
                                // headerBarBg (#0B0B0B); everything between them is 100% TRANSPARENT
                                // so the #191919 transcript canvas flows directly up to the header edge.
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(26.dp)
                                        .drawBehind {
                                            val r = 26.dp.toPx().coerceAtMost(size.height)
                                            val c = r * 0.5522848f
                                            // Top-left concave fillet (header black outside the rounded corner)
                                            val left = Path().apply {
                                                moveTo(0f, 0f)
                                                lineTo(r, 0f)
                                                cubicTo(r - c, 0f, 0f, r - c, 0f, r)
                                                close()
                                            }
                                            // Top-right concave fillet
                                            val right = Path().apply {
                                                moveTo(size.width, 0f)
                                                lineTo(size.width - r, 0f)
                                                cubicTo(size.width - r + c, 0f, size.width, r - c, size.width, r)
                                                close()
                                            }
                                            drawPath(left, color = headerBarBg)
                                            drawPath(right, color = headerBarBg)
                                        }
                                )
                            }
                        }

                        // Scroll-to-bottom floating Liquid-Glass button (exact reference video #3)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showScrollBottom,
                            enter = fadeIn(tween(190, easing = AtomindMotion.EmphasizedDecelerate)) +
                                scaleIn(AtomindMotion.spatialFast(), initialScale = 0.78f) +
                                slideInVertically(AtomindMotion.spatialFast()) { it / 2 },
                            exit = fadeOut(tween(130, easing = AtomindMotion.EmphasizedAccelerate)) +
                                scaleOut(tween(130), targetScale = 0.78f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .then(liftModifier)
                                    .padding(bottom = composerHeightDp + 10.dp)
                        ) {
                            val scrollDownDesc = stringResource(R.string.chat_scroll_bottom)
                            val scrollDownClick: () -> Unit = {
                                autoFollow.value = true
                                scope.launch {
                                    if (messages.isNotEmpty()) {
                                        listState.animateScrollToItem(messages.lastIndex, scrollOffset = 100_000)
                                    }
                                }
                            }
                            if (isAuroraTheme) {
                                androidx.compose.material3.Surface(
                                    shape = CircleShape,
                                    color = palette.surfaceElevated,
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            tap()
                                            scrollDownClick()
                                        }
                                        .semantics { contentDescription = scrollDownDesc }
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = palette.textPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            } else {
                                androidx.compose.material3.Surface(
                                    shape = CircleShape,
                                    color = if (palette.isDark) Color(0xFF1F1F1F) else palette.surfaceElevated,
                                    shadowElevation = 8.dp,
                                    border = androidx.compose.foundation.BorderStroke(0.75.dp, palette.border),
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            tap()
                                            scrollDownClick()
                                        }
                                        .semantics { contentDescription = scrollDownDesc }
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = palette.textPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Standalone floating web-search chip removed per user feedback.

                        // Global status pill: manual /compact and /reset do not set generating=true,
                        // so the thinking bubble never renders their agentStatus. Show it here.
                        val statusPillText = agentStatus?.takeIf { it.isNotBlank() && !generating }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = statusPillText != null,
                            enter = fadeIn(tween(160)) + slideInVertically(tween(180)) { it / 3 },
                            exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 3 },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .then(liftModifier)
                                    .padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    bottom = composerHeightDp + if (showScrollBottom) 58.dp else 12.dp
                                )
                        ) {
                            if (statusPillText != null) {
                                GlobalStatusPill(text = statusPillText)
                            }
                        }

                        // Bottom floating Liquid-Glass Composer (smoothly rides IME)
                        if (isAuroraTheme && messages.isNotEmpty()) {
                            // Balanced translucent bottom veil: right between the too-sheer (0.72) and
                            // solid-ink (0.99) passes so peeking text softens cleanly without a black slab.
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .then(liftModifier)
                                        .fillMaxWidth()
                                    .height(composerHeightDp + 26.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            0.30f to palette.background.copy(alpha = 0.22f),
                                            0.62f to palette.background.copy(alpha = 0.56f),
                                            0.84f to palette.background.copy(alpha = 0.78f),
                                            1f to palette.background.copy(alpha = 0.86f)
                                        )
                                    )
                            )
                        }
                        LiquidComposer(
                            ui = composerUi,
                            draft = draft,
                            onDraftChange = setDraft,
                            onSend = { sendDraft() },
                            onStop = { vm.stop() },
                            onAttach = openWarmAttach,
                            onRemovePending = { vm.removePending(it.id) },
                            onRequestModel = {
                                menuLevel = 0
                                modelMenuOpen = !modelMenuOpen
                            },
                            modelMenuOpen = modelMenuOpen,
                            attachMenuOpen = showAttach,
                            onToggleSearch = { vm.setWebSearch(!(state.conversation?.webSearch ?: false)) },
                            recording = state.recording,
                            transcribing = state.transcribing,
                            onToggleVoice = { toggleVoice() },
                            onCancelVoice = { vm.cancelVoiceRecording() },
                            levelProvider = { vm.voiceLevel() },
                            onTop = { composerTopPx = it },
                            onHeight = { composerHeightPx = it },
                            onAttachBounds = { l, t, r, b ->
                                attachBtnLeftPx = l
                                attachBtnTopPx = t
                                attachBtnRightPx = r
                                attachBtnBottomPx = b
                            },
                            voiceTranscript = state.voiceTranscript,
                            onVoiceConsumed = { vm.consumeVoiceTranscript() },
                            onComposerFocus = {
                                composerFocused = it
                                if (it) {
                                    showAttach = false
                                    warmAttachBelowComposer = false
                                    showInlineGallery = false
                                }
                            },
                            imeVisible = imeVisible,
                            modifier = Modifier.align(Alignment.BottomCenter).then(liftModifier)
                        )

                        // Floating Liquid-Glass Model Menu with smooth enter/exit animation
                        AnimatedVisibility(
                            visible = modelMenuOpen,
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(140)),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(palette.scrim.copy(alpha = 0.28f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { modelMenuOpen = false }
                            )
                        }
                        AnimatedVisibility(
                            visible = modelMenuOpen,
                            enter = fadeIn(tween(200, easing = AtomindMotion.EmphasizedDecelerate)) +
                                scaleIn(AtomindMotion.spatialFast(), initialScale = 0.92f) +
                                slideInVertically(AtomindMotion.spatialFast()) { if (isAuroraTheme) -it / 6 else it / 5 },
                            exit = fadeOut(tween(140, easing = AtomindMotion.EmphasizedAccelerate)) +
                                scaleOut(tween(140), targetScale = 0.92f),
                            modifier = if (isAuroraTheme) {
                                Modifier
                                    .align(Alignment.TopStart)
                                    .statusBarsPadding()
                                    .padding(start = 52.dp, top = 54.dp, end = 16.dp)
                            } else {
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .imePadding()
                                    .padding(start = 16.dp, end = 16.dp, bottom = composerHeightDp + 10.dp)
                            }
                        ) {
                            if (isAuroraTheme) {
                                AuroraModelDropdown(
                                    state = state,
                                    level = menuLevel,
                                    query = modelQuery,
                                    onQuery = { modelQuery = it },
                                    onLevel = { menuLevel = it },
                                    onPickModel = { pid, mid ->
                                        vm.setConversationModel(pid, mid)
                                        modelMenuOpen = false
                                    },
                                    onPickEffort = { vm.selectEffort(it) },
                                    onDismiss = { modelMenuOpen = false }
                                )
                            } else {
                                LiquidModelMenu(
                                    state = state,
                                    level = menuLevel,
                                    query = modelQuery,
                                    onQuery = { modelQuery = it },
                                    onLevel = { menuLevel = it },
                                    onPickModel = { pid, mid ->
                                        vm.setConversationModel(pid, mid)
                                        modelMenuOpen = false
                                    },
                                    onPickEffort = { vm.selectEffort(it) },
                                    onDismiss = { modelMenuOpen = false }
                                )
                            }
                        }
                    }
                )
            }
        }

        // --- Middle layer: soft dim scrim over the main canvas (tap or drag left to close) ---
        if (drawerOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Color.Black.copy(
                            alpha = (if (palette.isDark) 0.62f else 0.36f) * drawerProgress.value
                        )
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { closeDrawer() }
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Horizontal,
                        enabled = drawerOpen,
                        onDragStopped = { velocity ->
                            val target = when {
                                velocity > 750f -> 1f
                                velocity < -750f -> 0f
                                drawerProgress.value > 0.45f -> 1f
                                else -> 0f
                            }
                            scope.launch {
                                drawerProgress.animateTo(target, AtomindMotion.gestureSettle(), initialVelocity = velocity / drawerWidthPx)
                            }
                        }
                    )
            )
        }

        // --- Top layer: opaque drawer panel glides in from the left above the scrim ---
        if (drawerOpen) {
            val drawerWidthDp = with(density) { drawerWidthPx.toDp() }
            Box(
                modifier = Modifier
                    .width(drawerWidthDp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = (-1f + drawerProgress.value) * drawerWidthPx
                    }
            ) {
                if (isAuroraTheme) {
                    AuroraDrawerContent(
                        summaries = state.summaries,
                        currentConversationId = state.conversation?.id,
                        nickname = state.settings.userNickname,
                        avatarPath = state.settings.userAvatarPath,
                        incognito = state.settings.incognito,
                        focusSearchSignal = focusSearchSignal,
                        onNewChat = {
                            vm.newConversation()
                            closeDrawer()
                        },
                        onOpen = { id ->
                            vm.openConversation(id)
                            closeDrawer()
                        },
                        onDelete = { vm.deleteConversation(it) },
                        onRename = { renaming = it },
                        onSystemPromptFor = { summary ->
                            if (summary.id != conversation?.id) vm.openConversation(summary.id)
                            showOptions = true
                            closeDrawer()
                        },
                        onSettings = {
                            closeDrawer()
                            vm.navigate(com.atomind.chat.vm.Screen.Settings)
                        },
                        onProfile = {
                            closeDrawer()
                            vm.navigate(com.atomind.chat.vm.Screen.Profile(fromSettings = false))
                        },
                        onToggleIncognito = {
                            vm.toggleIncognito()
                            closeDrawer()
                        },
                        onSystemPromptIncognito = {
                            showOptions = true
                            closeDrawer()
                        },
                        onCloseDrawer = { closeDrawer() },
                        onTranslate = if (state.settings.moduleTranslateEnabled) {
                            {
                                closeDrawer()
                                vm.navigate(com.atomind.chat.vm.Screen.Translate)
                            }
                        } else null,
                        onRpLibrary = if (state.settings.rpEnabled && !state.settings.rpUninstalled) {
                            {
                                closeDrawer()
                                vm.navigate(com.atomind.chat.vm.Screen.RpLibrary)
                            }
                        } else null,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AtomindDrawerContent(
                        summaries = state.summaries,
                        currentConversationId = state.conversation?.id,
                        nickname = state.settings.userNickname,
                        avatarPath = state.settings.userAvatarPath,
                        incognito = state.settings.incognito,
                        focusSearchSignal = focusSearchSignal,
                        onNewChat = {
                            vm.newConversation()
                            closeDrawer()
                        },
                        onOpen = { id ->
                            vm.openConversation(id)
                            closeDrawer()
                        },
                        onDelete = { vm.deleteConversation(it) },
                        onRename = { renaming = it },
                        onSystemPromptFor = { summary ->
                            if (summary.id != conversation?.id) vm.openConversation(summary.id)
                            showOptions = true
                            closeDrawer()
                        },
                        onSettings = {
                            closeDrawer()
                            vm.navigate(com.atomind.chat.vm.Screen.Settings)
                        },
                        onProfile = {
                            closeDrawer()
                            vm.navigate(com.atomind.chat.vm.Screen.Profile(fromSettings = false))
                        },
                        onToggleIncognito = {
                            vm.toggleIncognito()
                            closeDrawer()
                        },
                        onSystemPromptIncognito = {
                            showOptions = true
                            closeDrawer()
                        },
                        onTranslate = if (state.settings.moduleTranslateEnabled) {
                            {
                                closeDrawer()
                                vm.navigate(com.atomind.chat.vm.Screen.Translate)
                            }
                        } else null,
                        onRpLibrary = if (state.settings.rpEnabled && !state.settings.rpUninstalled) {
                            {
                                closeDrawer()
                                vm.navigate(com.atomind.chat.vm.Screen.RpLibrary)
                            }
                        } else null,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (!isAuroraTheme && drawerProgress.value > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(0.75.dp)
                            .background(palette.border)
                    )
                }
            }
        }
    }

    // --- dialogs & sheets ---
    if (showSummary) {
        val comp = state.conversation?.compaction
        val summary = comp?.summary.orEmpty()
        val metaLine = buildList {
            if (comp != null && comp.covered > 0) add("已折叠 ${comp.covered} 条消息")
            if (comp != null && comp.tokensBefore > 0 && comp.tokensAfter > 0) {
                add("${comp.tokensBefore} → ${comp.tokensAfter} tokens")
            } else if (comp != null && comp.tokensBefore > 0) {
                add("${comp.tokensBefore} tokens")
            }
        }.joinToString(" · ")
        AlertDialog(
            onDismissRequest = { showSummary = false },
            containerColor = palette.sheetBackground,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            shape = SquircleShape(AtomindDimens.sheetRadius),
            title = { Text(stringResource(R.string.context_summary_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent
                        )
                    }
                    Text(
                        text = summary.ifBlank { stringResource(R.string.context_summary_empty) },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            },
            dismissButton = {
                if (summary.isNotBlank()) {
                    TextButton(onClick = { vm.copyToClipboard(summary) }) {
                        Text("复制摘要", color = palette.textSecondary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSummary = false }) { Text(stringResource(R.string.action_close), color = palette.accent) }
            }
        )
    }
    if (showOptions && conversation != null) {
        ChatOptionsSheet(
            state = state,
            onDismiss = { showOptions = false },
            onSavePrompt = { text, enabled ->
                vm.setSystemPrompt(text)
                vm.setSystemPromptEnabled(enabled)
            },
            onSaveAsPreset = { name, content -> vm.addPromptPreset(name, content) },
            canWebSearch = state.conversationProvider?.baseUrl?.contains("api.deepseek.com") == true &&
                state.currentModel?.id?.startsWith("deepseek-flash") == true,
            webSearch = conversation.webSearch,
            onWebSearch = { vm.setWebSearch(it) },
            onAddSystemImage = { uri -> vm.addSystemImage(uri, "system-image.jpg") },
            onRemoveSystemImage = { id -> vm.removeSystemImage(id) }
        )
    }
    val isAuroraAttach = style == DesignStyle.AURORA
    val attachBottomDp = with(density) { composerHeightPx.toDp() }.coerceAtLeast(64.dp)
    // Claude (WARM) floating attach menu rendered in an app-owned WindowManager sub-panel:
    // - Never dims the screen (no scrim overlay).
    // - Keeps EditText focus, orange cursor, and soft keyboard completely alive.
    // - Uses TYPE_APPLICATION_PANEL + FLAG_NOT_FOCUSABLE (without FLAG_ALT_FOCUSABLE_IM),
    //   which per AOSP WindowManager.java Z-orders independently ON TOP of the IME layer.
    // - ACTION_OUTSIDE passes screen coords to distinguish tapping `+` vs empty space.
    val warmAttachOpen = showAttach && !isAuroraAttach
    var warmAttachLastDropDown by remember { mutableStateOf(false) }
    LaunchedEffect(warmAttachOpen, warmAttachBelowComposer) {
        if (warmAttachOpen) warmAttachLastDropDown = warmAttachBelowComposer
    }
    val warmAttachDropDown = if (warmAttachOpen) warmAttachBelowComposer else warmAttachLastDropDown
    val dropDownOffsetFromBottomPx = with(density) {
        // Anchor right below the input field text area (just touching the top of the `+` row)
        // so the composer's text box stays unobstructed while the menu drops over the keyboard.
        (maxOf(liftBottomDp, panelSlotHeightDp) + 64.dp).roundToPx()
    }
    val aboveComposerOffsetFromBottomPx = with(density) {
        (attachBottomDp + 2.dp).roundToPx()
    }
    val warmMenuStartPx = with(density) {
        (if (warmAttachDropDown) 6.dp else AtomindDimens.gutter).roundToPx()
    }
    WarmAttachAboveImePopup(
        visible = warmAttachOpen,
        dropDown = warmAttachDropDown,
        startOffsetPx = warmMenuStartPx,
        anchorFromBottomPx = if (warmAttachDropDown) dropDownOffsetFromBottomPx else aboveComposerOffsetFromBottomPx,
        onDismiss = dismissAttachFromOutside
    ) {
        WarmAttachMenu(
            model = state.currentModel,
            onDismiss = closeAttachAll,
            onTakePhoto = { closeAttachAll(); launchCameraPhoto() },
            onRecordVideo = { closeAttachAll(); launchCameraVideo() },
            onPhoto = { openGallery() },
            onFile = { closeAttachAll(); fileLauncher.launch(arrayOf("*/*")) },
            onAudio = { closeAttachAll(); audioLauncher.launch(arrayOf("audio/*")) }
        )
    }
    // Inline gallery panel occupying the exact IME slot directly below the composer.
    AnimatedVisibility(
        visible = showInlineGallery,
        enter = fadeIn(tween(150, easing = AtomindMotion.EmphasizedDecelerate)) +
            slideInVertically(AtomindMotion.spatialFast()) { it },
        exit = fadeOut(tween(120, easing = AtomindMotion.EmphasizedAccelerate)) +
            slideOutVertically(tween(150, easing = AtomindMotion.EmphasizedAccelerate)) { it },
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showInlineGallery = false }
            )
            InlineMediaPicker(
                onDismiss = { showInlineGallery = false },
                onConfirm = { picked ->
                    picked.forEach { item ->
                        if (item.isVideo) vm.addVideo(item.uri, item.name)
                        else vm.addImage(item.uri, item.name)
                    }
                    showInlineGallery = false
                },
                onOpenSystemPicker = {
                    showInlineGallery = false
                    photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                },
                onManageAccess = {
                    mediaPermissionLauncher.launch(mediaPermissionsToRequest())
                },
                reloadKey = galleryReloadKey,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .height(liftBottomDp.coerceAtLeast(panelSlotHeightDp))
            )
        }
    }
    if (showAttach && isAuroraAttach) {
        AttachSheet(
            model = state.currentModel,
            onDismiss = { showAttach = false },
            onPhoto = {
                showAttach = false
                openGallery()
            },
            onCamera = {
                showAttach = false
                launchCamera()
            },
            onAudio = {
                showAttach = false
                audioLauncher.launch(arrayOf("audio/*"))
            },
            onFile = {
                showAttach = false
                fileLauncher.launch(arrayOf("*/*"))
            }
        )
    }
    editing?.let { message ->
        EditMessageDialog(
            initialText = message.text,
            onDismiss = { editing = null },
            onSave = { text ->
                vm.editMessage(message.id, text)
                editing = null
            }
        )
    }
    renaming?.let { summary ->
        RenameDialog(
            initial = summary.title,
            onDismiss = { renaming = null },
            onConfirm = { title ->
                vm.renameConversation(summary.id, title)
                renaming = null
            }
        )
    }
    translatingText?.let { source ->
        TranslationSheet(
            text = source,
            provider = state.conversationProvider,
            model = state.currentModel,
            onDismiss = { translatingText = null },
            onCopy = { translated -> vm.copyToClipboard(translated) }
        )
    }
}

@Composable
private fun FlatHeaderCircleButton(
    background: Color,
    contentDescription: String,
    onClick: () -> Unit,
    sizeDp: Int = 42,
    content: @Composable () -> Unit
) {
    val tap = rememberTapFeedback()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = AtomindCirclePressIndication,
                onClick = { tap(); onClick() }
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun FlatHeaderSegmentButton(
    contentDescription: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val tap = rememberTapFeedback()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .width(44.dp)
            .fillMaxHeight()
            .clickable(
                interactionSource = interaction,
                indication = AtomindCirclePressIndication,
                onClick = { tap(); onClick() }
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun GlassCircleButton(
    contentDescription: String,
    onClick: () -> Unit,
    sizeDp: Int = 42,
    strong: Boolean = false,
    content: @Composable () -> Unit
) {
    val tap = rememberTapFeedback()
    val interaction = remember { MutableInteractionSource() }
    LiquidGlassSurface(
        modifier = Modifier
            .size(sizeDp.dp)
            .clickable(
                interactionSource = interaction,
                indication = AtomindCirclePressIndication,
                onClick = { tap(); onClick() }
            )
            .semantics { this.contentDescription = contentDescription },
        shape = CircleShape,
        cornerRadius = (sizeDp / 2).dp,
        isCapsule = true,
        style = defaultPillGlassStyle(strong = strong),
        shadowElevation = if (strong) 10.dp else 5.dp
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun RenameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val palette = LocalAtomindPalette.current
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.sheetBackground,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        shape = SquircleShape(AtomindDimens.sheetRadius),
        title = { Text(stringResource(R.string.action_rename), style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = limitTitleHalfWidth(it, 24) },
                singleLine = true,
                shape = SquircleShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    cursorColor = palette.accent,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) {
                Text(stringResource(R.string.action_save), color = palette.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
            }
        }
    )
}

@Composable
private fun CompactedBanner(count: Int, tokens: Int, tokensAfter: Int = 0, onClick: () -> Unit) {
    val palette = LocalAtomindPalette.current
    fun fmtTokens(n: Int): String = if (n >= 1000) {
        val k = n / 1000.0
        if (k >= 10.0) "${k.toInt()}k" else String.format(java.util.Locale.ROOT, "%.1fk", k)
    } else n.toString()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 10.dp)
            .clip(SquircleShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = when {
                tokens > 0 && tokensAfter > 0 ->
                    stringResource(R.string.context_compacted_range_fmt, fmtTokens(tokens), fmtTokens(tokensAfter))
                tokens > 0 ->
                    stringResource(R.string.context_compacted_fmt, count, tokens)
                else ->
                    stringResource(R.string.context_folded_fmt, count)
            },
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.context_view_summary),
            style = MaterialTheme.typography.labelSmall,
            color = palette.accent
        )
    }
}

/** Restrained capsule with a small spinner for long-running status outside a reply bubble. */
@Composable
private fun GlobalStatusPill(text: String, modifier: Modifier = Modifier) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(palette.surfaceElevated.copy(alpha = 0.94f))
            .border(0.75.dp, palette.border, CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(12.dp),
            strokeWidth = 1.6.dp,
            color = palette.accent
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Hosts the WARM attach menu in an app-owned WindowManager sub-panel layered ABOVE the IME
 * without requiring SYSTEM_ALERT_WINDOW, without dimming the screen, and without hiding the
 * soft keyboard.
 *
 * Key Android WindowManager layering rules (AOSP WindowState.canBeImeTarget / mayUseInputMethod):
 * - FLAG_NOT_FOCUSABLE | FLAG_ALT_FOCUSABLE_IM -> canBeImeTarget() == true -> placed BELOW IME.
 * - FLAG_NOT_FOCUSABLE WITHOUT FLAG_ALT_FOCUSABLE_IM -> cannot be IME target, never steals
 *   focus/cursor from the Activity's EditText, AND Z-orders independently ON TOP of the IME.
 * - FLAG_NOT_TOUCH_MODAL + FLAG_WATCH_OUTSIDE_TOUCH -> taps outside fire ACTION_OUTSIDE to
 *   dismiss cleanly without a dim scrim or blocking touches on the underlying UI; raw coords
 *   are converted to Activity-window space so tapping `+` closes instead of bouncing back open.
 */
@Composable
private fun WarmAttachAboveImePopup(
    visible: Boolean,
    dropDown: Boolean,
    startOffsetPx: Int,
    anchorFromBottomPx: Int,
    onDismiss: (rawX: Float, rawY: Float) -> Unit,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current
    val parentComposition = rememberCompositionContext()
    val currentContent by rememberUpdatedState(content)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentDropDown by rememberUpdatedState(dropDown)
    // Drive enter/exit animation state inside the attached window so the very first frame
    // after addView smoothly plays the enter animation instead of popping in already settled.
    var contentVisible by remember { mutableStateOf(false) }
    val currentContentVisible by rememberUpdatedState(contentVisible)
    // Track last exit-animation completion so fast re-taps re-show cleanly without race.
    var attachGeneration by remember { mutableIntStateOf(0) }

    val windowManager = remember(context) {
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }
    val composeView = remember(view) {
        object : android.widget.FrameLayout(context) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    if (currentContentVisible) {
                        val winOrigin = IntArray(2)
                        view.getLocationOnScreen(winOrigin)
                        // Convert raw screen coords into Activity-window coords to match onAttachBounds.
                        currentOnDismiss(ev.rawX - winOrigin[0], ev.rawY - winOrigin[1])
                    }
                    return false
                }
                return super.dispatchTouchEvent(ev)
            }

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    currentOnDismiss(-1f, -1f)
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setViewTreeLifecycleOwner(view.findViewTreeLifecycleOwner())
            setViewTreeViewModelStoreOwner(view.findViewTreeViewModelStoreOwner())
            setViewTreeSavedStateRegistryOwner(view.findViewTreeSavedStateRegistryOwner())
            setBackgroundColor(AndroidColor.TRANSPARENT)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            val innerCompose = ComposeView(context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setParentCompositionContext(parentComposition)
                setViewTreeLifecycleOwner(view.findViewTreeLifecycleOwner())
                setViewTreeViewModelStoreOwner(view.findViewTreeViewModelStoreOwner())
                setViewTreeSavedStateRegistryOwner(view.findViewTreeSavedStateRegistryOwner())
                setBackgroundColor(AndroidColor.TRANSPARENT)
                setContent {
                val d = currentDropDown
                AnimatedVisibility(
                    visible = currentContentVisible,
                    enter = fadeIn(tween(190, easing = AtomindMotion.EmphasizedDecelerate)) +
                        scaleIn(
                            animationSpec = AtomindMotion.spatialFast(),
                            initialScale = 0.86f,
                            transformOrigin = TransformOrigin(0.08f, if (d) 0f else 1f)
                        ) +
                        slideInVertically(AtomindMotion.spatialFast()) { h -> if (d) -h / 5 else h / 5 },
                    exit = fadeOut(tween(130, easing = AtomindMotion.EmphasizedAccelerate)) +
                        scaleOut(
                            animationSpec = tween(130, easing = AtomindMotion.EmphasizedAccelerate),
                            targetScale = 0.88f,
                            transformOrigin = TransformOrigin(0.08f, if (d) 0f else 1f)
                        ) +
                        slideOutVertically(tween(130, easing = AtomindMotion.EmphasizedAccelerate)) { h -> if (d) -h / 7 else h / 7 }
                ) {
                    currentContent()
                }
                }
            }
            addView(
                innerCompose,
                android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    val layoutParams = remember(view) {
        WindowManager.LayoutParams().apply {
            type = WindowManager.LayoutParams.TYPE_APPLICATION_PANEL
            width = WindowManager.LayoutParams.WRAP_CONTENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            format = PixelFormat.TRANSLUCENT
            // FLAG_NOT_FOCUSABLE (WITHOUT FLAG_ALT_FOCUSABLE_IM) per AOSP WindowManager.java:
            // - Never takes window focus, so the EditText keeps its orange cursor & IME connection.
            // - Z-orders independently above the IME layer (unlike NOT_FOCUSABLE | ALT_FOCUSABLE_IM,
            //   which forces canBeImeTarget()=true and drops the panel behind the keyboard).
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            gravity = Gravity.BOTTOM or Gravity.START
        }
    }

    var attached by remember { mutableStateOf(false) }
    var shouldStayMounted by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) {
            attachGeneration++
            shouldStayMounted = true
            contentVisible = true
        } else if (attached || shouldStayMounted) {
            val gen = attachGeneration
            contentVisible = false
            // Keep the sub-window attached briefly so the exit animation completes.
            delay(160)
            if (attachGeneration == gen) {
                shouldStayMounted = false
            }
        }
    }

    val screenHeightPx = view.rootView.height.takeIf { it > 0 } ?: context.resources.displayMetrics.heightPixels
    val targetGravity = if (dropDown) (Gravity.TOP or Gravity.START) else (Gravity.BOTTOM or Gravity.START)
    val targetY = if (dropDown) (screenHeightPx - anchorFromBottomPx).coerceAtLeast(0) else anchorFromBottomPx

    LaunchedEffect(shouldStayMounted, targetGravity, startOffsetPx, targetY, view.windowToken, visible) {
        val token = view.windowToken ?: return@LaunchedEffect
        layoutParams.token = token
        layoutParams.gravity = targetGravity
        layoutParams.x = startOffsetPx
        layoutParams.y = targetY
        if (shouldStayMounted) {
            if (!attached) {
                runCatching { windowManager.addView(composeView, layoutParams) }
                    .onSuccess { attached = true }
            } else {
                runCatching { windowManager.updateViewLayout(composeView, layoutParams) }
            }
        } else if (attached) {
            runCatching { windowManager.removeViewImmediate(composeView) }
            attached = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (attached) {
                runCatching { windowManager.removeViewImmediate(composeView) }
                attached = false
            }
            (composeView.getChildAt(0) as? ComposeView)?.disposeComposition()
        }
    }
}
