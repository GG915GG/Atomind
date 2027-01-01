package com.atomind.chat.ui.translate

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atomind.chat.R
import com.atomind.chat.data.translate.SavedPhrase
import com.atomind.chat.data.translate.TranslateLanguage
import com.atomind.chat.data.translate.TranslatePhrasebook
import com.atomind.chat.ui.design.AtomindCirclePressIndication
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.AtomindPressIndication
import com.atomind.chat.ui.theme.AtomindPalette
import com.atomind.chat.ui.theme.LocalAtomindPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private enum class TranslateMode {
    MAIN,
    VOICE,
    SAVED
}

private enum class PickerSide {
    SOURCE,
    TARGET
}

/** Derived surface/accent colors faithful to the reference dark/light layered card aesthetic while honoring Atomind palette. */
private data class TranslateColors(
    val canvas: Color,
    val dock: Color,
    val pillSurface: Color,
    val chipContainer: Color,
    val chipContent: Color,
    val primaryFab: Color,
    val onPrimaryFab: Color,
    val secondaryCircle: Color,
    val onSecondaryCircle: Color,
    val handle: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val danger: Color,
    val starActive: Color
)

@Composable
private fun rememberTranslateColors(palette: AtomindPalette): TranslateColors {
    return remember(palette) {
        if (palette.isDark) {
            val dockTint = lerp(palette.surface, Color(0xFF1F2729), 0.55f)
            val canvasTint = lerp(palette.surfaceSunken, Color(0xFF0E1213), 0.65f)
            val fabTint = lerp(Color(0xFFB3DCEB), palette.accent, 0.14f)
            TranslateColors(
                canvas = canvasTint,
                dock = dockTint,
                pillSurface = canvasTint,
                chipContainer = Color(0xFF283438),
                chipContent = Color(0xFFD2E4EA),
                primaryFab = fabTint,
                onPrimaryFab = Color(0xFF10242B),
                secondaryCircle = Color(0xFF2A3538),
                onSecondaryCircle = Color(0xFFDCE7EA),
                handle = Color(0xFF3E4A4D),
                divider = palette.dividerSubtle,
                textPrimary = palette.textPrimary,
                textSecondary = palette.textSecondary,
                textMuted = palette.textTertiary,
                accent = fabTint,
                danger = palette.danger,
                starActive = Color(0xFFF5C563)
            )
        } else {
            val dockTint = lerp(palette.surface, Color(0xFFE7EEF2), 0.55f)
            val fabTint = lerp(Color(0xFFBFDDF0), palette.accent, 0.18f)
            TranslateColors(
                canvas = palette.surfaceElevated,
                dock = dockTint,
                pillSurface = palette.surfaceElevated,
                chipContainer = Color(0xFFE5EEF4),
                chipContent = Color(0xFF183847),
                primaryFab = fabTint,
                onPrimaryFab = Color(0xFF0E2938),
                secondaryCircle = Color(0xFFDCE6EC),
                onSecondaryCircle = Color(0xFF1D3440),
                handle = Color(0xFFB7C5CC),
                divider = palette.dividerSubtle,
                textPrimary = palette.textPrimary,
                textSecondary = palette.textSecondary,
                textMuted = palette.textTertiary,
                accent = palette.accent,
                danger = palette.danger,
                starActive = Color(0xFFD99418)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateScreen(
    onBack: () -> Unit,
    phrasebook: TranslatePhrasebook,
    onTranslate: (
        text: String,
        sourceLang: TranslateLanguage,
        targetLang: TranslateLanguage,
        onDelta: (String) -> Unit,
        onDone: (String) -> Unit,
        onError: (String) -> Unit
    ) -> (() -> Unit),
    onStartVoice: ((onTranscript: (String) -> Unit, onError: (String) -> Unit) -> (() -> Unit))? = null,
    onPickCameraImage: (() -> Unit)? = null,
    modelBadgeText: String? = null,
    onOpenModelHint: (() -> Unit)? = null
) {
    val palette = LocalAtomindPalette.current
    val colors = rememberTranslateColors(palette)
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val locale = remember { Locale.getDefault() }

    // Localized feedback strings
    val copiedMsg = stringResource(R.string.tr_page_copied)
    val savedAddedMsg = stringResource(R.string.tr_page_saved_added)
    val savedDeletedMsg = stringResource(R.string.tr_page_saved_deleted)
    val clipboardEmptyMsg = stringResource(R.string.tr_page_clipboard_empty)
    val autoSwapHint = stringResource(R.string.tr_page_auto_swap_hint)
    val voiceUnavailableMsg = stringResource(R.string.tr_page_voice_unavailable)
    val cameraUnavailableMsg = stringResource(R.string.tr_page_camera_unavailable)

    // Core screen state
    var mode by remember { mutableStateOf(TranslateMode.MAIN) }
    var sourceLang by remember { mutableStateOf(TranslateLanguage.ZH_CN) }
    var targetLang by remember { mutableStateOf(TranslateLanguage.EN) }
    var inputText by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isTranslating by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf<String?>(null) }
    var swapRotationTarget by remember { mutableFloatStateOf(0f) }
    var swapGeneration by remember { mutableIntStateOf(0) }
    var pickerSide by remember { mutableStateOf<PickerSide?>(null) }
    var savedPhrases by remember { mutableStateOf(phrasebook.list()) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var translateRequestId by remember { mutableIntStateOf(0) }

    // Active cancellation callbacks
    var cancelTranslate by remember { mutableStateOf<(() -> Unit)?>(null) }
    var stopVoice by remember { mutableStateOf<(() -> Unit)?>(null) }

    val isCurrentSaved = remember(inputText, targetLang, savedPhrases) {
        inputText.isNotBlank() && phrasebook.isSaved(inputText, targetLang.code)
    }

    val swapRotation by animateFloatAsState(
        targetValue = swapRotationTarget,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
        label = "lang-swap-rotation"
    )

    fun showToast(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun stopActiveTranslation() {
        cancelTranslate?.invoke()
        cancelTranslate = null
        isTranslating = false
    }

    fun stopActiveVoice() {
        stopVoice?.invoke()
        stopVoice = null
        isListening = false
    }

    fun triggerTranslation(raw: String, src: TranslateLanguage = sourceLang, dst: TranslateLanguage = targetLang) {
        val text = raw.trim()
        stopActiveTranslation()
        if (text.isEmpty()) {
            translatedText = ""
            errorText = null
            return
        }
        val reqId = translateRequestId + 1
        translateRequestId = reqId
        isTranslating = true
        errorText = null
        translatedText = ""
        val builder = StringBuilder()
        val canceller = onTranslate(
            text,
            src,
            dst,
            { delta ->
                if (translateRequestId == reqId) {
                    builder.append(delta)
                    translatedText = builder.toString()
                }
            },
            { finalResult ->
                if (translateRequestId == reqId) {
                    translatedText = if (finalResult.isNotBlank()) finalResult else builder.toString()
                    isTranslating = false
                    cancelTranslate = null
                }
            },
            { err ->
                if (translateRequestId == reqId) {
                    errorText = err
                    isTranslating = false
                    cancelTranslate = null
                }
            }
        )
        cancelTranslate = canceller
    }

    fun enterVoiceMode() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        focusManager.clearFocus()
        keyboard?.hide()
        voiceError = null
        mode = TranslateMode.VOICE
        if (onStartVoice == null) {
            isListening = false
            voiceError = voiceUnavailableMsg
            return
        }
        stopActiveVoice()
        isListening = true
        val stopper = onStartVoice(
            { transcript ->
                inputText = transcript
            },
            { err ->
                voiceError = err
                isListening = false
                stopVoice = null
            }
        )
        stopVoice = stopper
    }

    fun exitVoiceToMain(runTranslate: Boolean = false) {
        stopActiveVoice()
        mode = TranslateMode.MAIN
        if (runTranslate && inputText.isNotBlank()) {
            triggerTranslation(inputText)
        }
    }

    fun swapLanguages() {
        if (sourceLang.isAuto) {
            showToast(autoSwapHint)
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val oldSrc = sourceLang
        val oldDst = targetLang
        sourceLang = oldDst
        targetLang = oldSrc
        swapRotationTarget += 180f
        swapGeneration += 1
        if (inputText.isNotBlank()) {
            val nextInput = if (translatedText.isNotBlank()) translatedText else inputText
            inputText = nextInput
            triggerTranslation(nextInput, sourceLang, targetLang)
        }
    }

    fun toggleSaveCurrent() {
        val src = inputText.trim()
        val dst = translatedText.trim()
        if (src.isEmpty() || dst.isEmpty()) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (phrasebook.isSaved(src, targetLang.code)) {
            phrasebook.removeMatching(src, targetLang.code)
            savedPhrases = phrasebook.list()
            showToast(savedDeletedMsg)
        } else {
            phrasebook.add(src, dst, sourceLang.code, targetLang.code)
            savedPhrases = phrasebook.list()
            showToast(savedAddedMsg)
        }
    }

    fun copyTranslation(text: String) {
        if (text.isBlank()) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        clipboard.setText(AnnotatedString(text))
        copiedFeedback = true
        showToast(copiedMsg)
    }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(1600)
            copiedFeedback = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cancelTranslate?.invoke()
            stopVoice?.invoke()
        }
    }

    BackHandler {
        when (mode) {
            TranslateMode.MAIN -> onBack()
            TranslateMode.VOICE -> exitVoiceToMain(runTranslate = false)
            TranslateMode.SAVED -> mode = TranslateMode.MAIN
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.dock)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        AnimatedContent(
            targetState = mode,
            transitionSpec = { (targetState to initialState).let { (target, from) ->
                when {
                    target == TranslateMode.SAVED -> {
                        (slideInHorizontally(tween(300, easing = AtomindMotion.EmphasizedDecelerate)) { -(it * 0.25f).toInt() } +
                            fadeIn(tween(220, easing = AtomindMotion.EmphasizedDecelerate)))
                            .togetherWith(
                                slideOutHorizontally(tween(240, easing = AtomindMotion.EmphasizedAccelerate)) { (it * 0.14f).toInt() } +
                                    fadeOut(tween(150, easing = AtomindMotion.EmphasizedAccelerate))
                            )
                    }
                    from == TranslateMode.SAVED -> {
                        (slideInHorizontally(tween(280, easing = AtomindMotion.EmphasizedDecelerate)) { (it * 0.22f).toInt() } +
                            fadeIn(tween(220, easing = AtomindMotion.EmphasizedDecelerate)))
                            .togetherWith(
                                slideOutHorizontally(tween(230, easing = AtomindMotion.EmphasizedAccelerate)) { -(it * 0.18f).toInt() } +
                                    fadeOut(tween(150, easing = AtomindMotion.EmphasizedAccelerate))
                            )
                    }
                    target == TranslateMode.VOICE -> {
                        (fadeIn(tween(240, easing = AtomindMotion.EmphasizedDecelerate)) +
                            scaleIn(tween(280, easing = AtomindMotion.EmphasizedDecelerate), initialScale = 0.97f))
                            .togetherWith(
                                fadeOut(tween(160, easing = AtomindMotion.EmphasizedAccelerate))
                            )
                    }
                    else -> {
                        (fadeIn(tween(240, easing = AtomindMotion.EmphasizedDecelerate)))
                            .togetherWith(
                                fadeOut(tween(170, easing = AtomindMotion.EmphasizedAccelerate)) +
                                    scaleOut(tween(180, easing = AtomindMotion.EmphasizedAccelerate), targetScale = 0.97f)
                            )
                    }
                }
            } },
            label = "translate-mode-switch"
        ) { currentMode ->
            when (currentMode) {
                TranslateMode.MAIN -> {
                    TranslateMainView(
                        colors = colors,
                        palette = palette,
                        locale = locale,
                        inputText = inputText,
                        onInputChange = { next ->
                            inputText = next
                            if (next.isBlank()) {
                                stopActiveTranslation()
                                translatedText = ""
                                errorText = null
                            }
                        },
                        translatedText = translatedText,
                        isTranslating = isTranslating,
                        errorText = errorText,
                        isSaved = isCurrentSaved,
                        copiedFeedback = copiedFeedback,
                        sourceLang = sourceLang,
                        targetLang = targetLang,
                        swapRotation = swapRotation,
                        swapGeneration = swapGeneration,
                        modelBadgeText = modelBadgeText,
                        onOpenSaved = {
                            savedPhrases = phrasebook.list()
                            mode = TranslateMode.SAVED
                        },
                        onOpenModelHint = onOpenModelHint,
                        onClose = onBack,
                        onPasteAndTranslate = {
                            val clip = clipboard.getText()?.text?.trim().orEmpty()
                            if (clip.isEmpty()) {
                                showToast(clipboardEmptyMsg)
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                inputText = clip
                                triggerTranslation(clip)
                            }
                        },
                        onTranslateNow = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            triggerTranslation(inputText)
                        },
                        onClear = {
                            stopActiveTranslation()
                            inputText = ""
                            translatedText = ""
                            errorText = null
                        },
                        onCopy = { copyTranslation(translatedText) },
                        onToggleSave = { toggleSaveCurrent() },
                        onPickSource = { pickerSide = PickerSide.SOURCE },
                        onPickTarget = { pickerSide = PickerSide.TARGET },
                        onSwap = { swapLanguages() },
                        onLiveClick = { enterVoiceMode() },
                        onVoiceClick = { enterVoiceMode() },
                        onCameraClick = {
                            if (onPickCameraImage != null) {
                                onPickCameraImage()
                            } else {
                                showToast(cameraUnavailableMsg)
                            }
                        }
                    )
                }

                TranslateMode.VOICE -> {
                    TranslateVoiceView(
                        colors = colors,
                        locale = locale,
                        sourceLang = sourceLang,
                        targetLang = targetLang,
                        transcript = inputText,
                        translatedText = translatedText,
                        isListening = isListening,
                        isTranslating = isTranslating,
                        voiceError = voiceError,
                        onBack = { exitVoiceToMain(runTranslate = false) },
                        onClear = {
                            inputText = ""
                            translatedText = ""
                            voiceError = null
                        },
                        onSwitchToText = { exitVoiceToMain(runTranslate = false) },
                        onInstantTranslate = {
                            if (inputText.isNotBlank()) {
                                triggerTranslation(inputText)
                            }
                        },
                        onStop = {
                            exitVoiceToMain(runTranslate = inputText.isNotBlank())
                        },
                        onPickSource = { pickerSide = PickerSide.SOURCE },
                        onPickTarget = { pickerSide = PickerSide.TARGET }
                    )
                }

                TranslateMode.SAVED -> {
                    TranslateSavedView(
                        colors = colors,
                        locale = locale,
                        phrases = savedPhrases,
                        onBack = { mode = TranslateMode.MAIN },
                        onRefresh = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            savedPhrases = phrasebook.refresh()
                        },
                        onCopy = { phrase ->
                            copyTranslation(phrase.translatedText)
                        },
                        onDelete = { phrase ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            phrasebook.remove(phrase.id)
                            savedPhrases = phrasebook.list()
                            showToast(savedDeletedMsg)
                        },
                        onSelect = { phrase ->
                            TranslateLanguage.findByCode(phrase.sourceLang)?.let { sourceLang = it }
                            TranslateLanguage.findByCode(phrase.targetLang)?.let { targetLang = it }
                            inputText = phrase.sourceText
                            translatedText = phrase.translatedText
                            errorText = null
                            mode = TranslateMode.MAIN
                        }
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp, start = 16.dp, end = 16.dp)
        )
    }

    // Language picker bottom sheet
    val activePicker = pickerSide
    if (activePicker != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val languages = if (activePicker == PickerSide.SOURCE) {
            TranslateLanguage.ALL
        } else {
            TranslateLanguage.TARGETS
        }
        val selectedCode = if (activePicker == PickerSide.SOURCE) sourceLang.code else targetLang.code
        val title = if (activePicker == PickerSide.SOURCE) {
            stringResource(R.string.tr_page_lang_source_title)
        } else {
            stringResource(R.string.tr_page_lang_target_title)
        }

        ModalBottomSheet(
            onDismissRequest = { pickerSide = null },
            sheetState = sheetState,
            containerColor = colors.dock,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            LanguagePickerSheetContent(
                title = title,
                languages = languages,
                selectedCode = selectedCode,
                colors = colors,
                locale = locale,
                onSelect = { chosen ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (activePicker == PickerSide.SOURCE) {
                        if (chosen.code == targetLang.code && !sourceLang.isAuto) {
                            targetLang = sourceLang
                        }
                        sourceLang = chosen
                    } else {
                        if (chosen.code == sourceLang.code) {
                            sourceLang = targetLang
                        }
                        targetLang = chosen
                    }
                    pickerSide = null
                    if (inputText.isNotBlank()) {
                        triggerTranslation(inputText, sourceLang, targetLang)
                    }
                }
            )
        }
    }
}

@Composable
private fun TranslateMainView(
    colors: TranslateColors,
    palette: AtomindPalette,
    locale: Locale,
    inputText: String,
    onInputChange: (String) -> Unit,
    translatedText: String,
    isTranslating: Boolean,
    errorText: String?,
    isSaved: Boolean,
    copiedFeedback: Boolean,
    sourceLang: TranslateLanguage,
    targetLang: TranslateLanguage,
    swapRotation: Float,
    swapGeneration: Int,
    modelBadgeText: String?,
    onOpenSaved: () -> Unit,
    onOpenModelHint: (() -> Unit)?,
    onClose: () -> Unit,
    onPasteAndTranslate: () -> Unit,
    onTranslateNow: () -> Unit,
    onClear: () -> Unit,
    onCopy: () -> Unit,
    onToggleSave: () -> Unit,
    onPickSource: () -> Unit,
    onPickTarget: () -> Unit,
    onSwap: () -> Unit,
    onLiveClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onCameraClick: () -> Unit
) {
    val badgeLabel = modelBadgeText?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.tr_page_badge_default)
    val scrollState = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize()) {
        // Top suspended card matching reference frame-001 / frame-004
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            color = colors.canvas,
            shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top header bar: Star | Brand Title + Badge | Close
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    IconButton(
                        onClick = onOpenSaved,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = stringResource(R.string.tr_page_saved_title),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val brandText = stringResource(R.string.tr_page_title_brand)
                        val suffixText = stringResource(R.string.tr_page_title_suffix)
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.textPrimary)) {
                                    append(brandText)
                                }
                                append(" ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = colors.textSecondary)) {
                                    append(suffixText)
                                }
                            },
                            fontSize = 20.sp,
                            letterSpacing = (-0.2).sp,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.chipContainer)
                                .then(
                                    if (onOpenModelHint != null) {
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = AtomindPressIndication,
                                            onClick = onOpenModelHint
                                        )
                                    } else Modifier
                                )
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = badgeLabel,
                                color = colors.chipContent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.secondaryCircle)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = AtomindCirclePressIndication,
                                onClick = onClose
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.tr_page_close),
                            tint = colors.onSecondaryCircle,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Main scrollable input + translation area
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 22.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            BasicTextField(
                                value = inputText,
                                onValueChange = onInputChange,
                                textStyle = TextStyle(
                                    color = colors.textPrimary,
                                    fontSize = 28.sp,
                                    lineHeight = 36.sp,
                                    fontWeight = FontWeight.Light
                                ),
                                cursorBrush = SolidColor(colors.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { onTranslateNow() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp),
                                decorationBox = { inner ->
                                    Box {
                                        if (inputText.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.tr_page_input_placeholder),
                                                color = colors.textMuted,
                                                fontSize = 28.sp,
                                                lineHeight = 36.sp,
                                                fontWeight = FontWeight.Light
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        AnimatedContent(
                            targetState = inputText.isNotEmpty(),
                            transitionSpec = { AtomindMotion.iconMorphTransform() },
                            label = "input-trailing-action"
                        ) { hasText ->
                            if (hasText) {
                                IconButton(
                                    onClick = onClear,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.tr_page_clear),
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = onPasteAndTranslate,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = stringResource(R.string.tr_page_translate_now),
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    // Empty state: Paste pill button (faithful to frame-001)
                    AnimatedVisibility(
                        visible = inputText.isEmpty() && translatedText.isEmpty() && !isTranslating,
                        enter = fadeIn(tween(200)) + scaleIn(tween(220), initialScale = 0.94f),
                        exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.94f)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.chipContainer)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = AtomindPressIndication,
                                    onClick = onPasteAndTranslate
                                )
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    tint = colors.chipContent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.tr_page_paste),
                                    color = colors.chipContent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Non-empty input quick Translate action pill when idle without result
                    AnimatedVisibility(
                        visible = inputText.isNotBlank() && !isTranslating,
                        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 4 },
                        exit = fadeOut(tween(120))
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.primaryFab)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = AtomindPressIndication,
                                        onClick = onTranslateNow
                                    )
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = null,
                                        tint = colors.onPrimaryFab,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.tr_page_translate_now),
                                        color = colors.onPrimaryFab,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Streaming translation result area
                    AnimatedContent(
                        targetState = when {
                            errorText != null -> "error"
                            isTranslating && translatedText.isEmpty() -> "loading"
                            translatedText.isNotEmpty() -> "result"
                            else -> "none"
                        },
                        transitionSpec = {
                            (fadeIn(tween(240, easing = AtomindMotion.EmphasizedDecelerate)) +
                                slideInVertically(tween(260, easing = AtomindMotion.EmphasizedDecelerate)) { it / 10 })
                                .togetherWith(fadeOut(tween(140, easing = AtomindMotion.EmphasizedAccelerate)))
                        },
                        label = "translation-result-state"
                    ) { state ->
                        when (state) {
                            "loading" -> {
                                Column(modifier = Modifier.padding(top = 28.dp)) {
                                    HorizontalDivider(color = colors.divider, thickness = 1.dp)
                                    Spacer(Modifier.height(22.dp))
                                    TranslationShimmerBlock(colors = colors)
                                }
                            }
                            "error" -> {
                                Column(modifier = Modifier.padding(top = 24.dp)) {
                                    HorizontalDivider(color = colors.divider, thickness = 1.dp)
                                    Spacer(Modifier.height(18.dp))
                                    Text(
                                        text = stringResource(R.string.tr_page_error_prefix, errorText.orEmpty()),
                                        color = colors.danger,
                                        fontSize = 15.sp,
                                        lineHeight = 22.sp
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.chipContainer)
                                            .clickable(onClick = onTranslateNow)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.tr_page_retry),
                                            color = colors.chipContent,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            "result" -> {
                                Column(modifier = Modifier.padding(top = 26.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(colors.divider)
                                    )
                                    Spacer(Modifier.height(20.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = targetLang.displayName(locale),
                                            color = colors.accent,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            IconButton(
                                                onClick = onToggleSave,
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isSaved) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                    contentDescription = stringResource(
                                                        if (isSaved) R.string.tr_page_unsave else R.string.tr_page_save
                                                    ),
                                                    tint = if (isSaved) colors.starActive else colors.textSecondary,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = onCopy,
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                AnimatedContent(
                                                    targetState = copiedFeedback,
                                                    transitionSpec = { AtomindMotion.iconMorphTransform() },
                                                    label = "copy-check"
                                                ) { copied ->
                                                    Icon(
                                                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                                        contentDescription = stringResource(R.string.tr_page_copy),
                                                        tint = if (copied) palette.success else colors.textSecondary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    StreamingTextWithCursor(
                                        text = translatedText,
                                        isStreaming = isTranslating,
                                        textColor = colors.accent,
                                        cursorColor = colors.accent
                                    )
                                }
                            }
                            else -> Spacer(Modifier.height(0.dp))
                        }
                    }
                }

                // Subtle bottom grab handle dot at bottom of floating card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.handle)
                    )
                }
            }
        }

        // Bottom fixed dock matching reference frame-001 / frame-004
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Language switch row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LanguageCapsule(
                    label = sourceLang.displayName(locale),
                    swapGeneration = swapGeneration,
                    colors = colors,
                    modifier = Modifier.weight(1f),
                    onClick = onPickSource
                )

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.dock)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = AtomindCirclePressIndication,
                            onClick = onSwap
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = stringResource(R.string.tr_page_swap),
                        tint = if (sourceLang.isAuto) colors.textMuted else colors.textPrimary,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(swapRotation)
                    )
                }

                LanguageCapsule(
                    label = targetLang.displayName(locale),
                    swapGeneration = swapGeneration,
                    colors = colors,
                    modifier = Modifier.weight(1f),
                    onClick = onPickTarget
                )
            }

            Spacer(Modifier.height(22.dp))

            // Three circular action buttons: Live | Mic (hero) | Camera
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockSecondaryAction(
                    icon = Icons.Rounded.Groups,
                    label = stringResource(R.string.tr_page_live),
                    colors = colors,
                    onClick = onLiveClick
                )

                // Center hero mic button (76.dp)
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(colors.primaryFab)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = AtomindCirclePressIndication,
                            onClick = onVoiceClick
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.tr_page_voice),
                        tint = colors.onPrimaryFab,
                        modifier = Modifier.size(30.dp)
                    )
                }

                DockSecondaryAction(
                    icon = Icons.Rounded.PhotoCamera,
                    label = stringResource(R.string.tr_page_camera),
                    colors = colors,
                    onClick = onCameraClick
                )
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun LanguageCapsule(
    label: String,
    swapGeneration: Int,
    colors: TranslateColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(colors.pillSurface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = AtomindPressIndication,
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = Pair(swapGeneration, label),
            transitionSpec = {
                (fadeIn(tween(200, easing = AtomindMotion.EmphasizedDecelerate)) +
                    slideInVertically(tween(220, easing = AtomindMotion.EmphasizedDecelerate)) { it / 3 })
                    .togetherWith(
                        fadeOut(tween(130, easing = AtomindMotion.EmphasizedAccelerate)) +
                            slideOutVertically(tween(140, easing = AtomindMotion.EmphasizedAccelerate)) { -it / 3 }
                    )
            },
            label = "lang-capsule-label"
        ) { (_, text) ->
            Text(
                text = text,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun DockSecondaryAction(
    icon: ImageVector,
    label: String,
    colors: TranslateColors,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(colors.secondaryCircle)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = AtomindCirclePressIndication,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = colors.onSecondaryCircle,
                modifier = Modifier.size(23.dp)
            )
        }
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun StreamingTextWithCursor(
    text: String,
    isStreaming: Boolean,
    textColor: Color,
    cursorColor: Color
) {
    val cursorAlpha = if (isStreaming) {
        val transition = rememberInfiniteTransition(label = "stream-cursor")
        transition.animateFloat(
            initialValue = 0.15f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(480), RepeatMode.Reverse),
            label = "cursor-alpha"
        ).value
    } else 0f

    Text(
        text = buildAnnotatedString {
            append(text)
            if (isStreaming) {
                withStyle(SpanStyle(color = cursorColor.copy(alpha = cursorAlpha), fontWeight = FontWeight.Bold)) {
                    append(" ▍")
                }
            }
        },
        color = textColor,
        fontSize = 26.sp,
        lineHeight = 35.sp,
        fontWeight = FontWeight.Normal
    )
}

@Composable
private fun TranslationShimmerBlock(colors: TranslateColors) {
    val transition = rememberInfiniteTransition(label = "tr-shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(tween(820, easing = LinearEasing), RepeatMode.Reverse),
        label = "shimmer-alpha"
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.tr_page_translating),
            color = colors.accent.copy(alpha = alpha),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.chipContainer.copy(alpha = alpha))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.56f)
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.chipContainer.copy(alpha = alpha * 0.85f))
        )
    }
}

/** Voice listening state faithfully aligned with reference frame-002. */
@Composable
private fun TranslateVoiceView(
    colors: TranslateColors,
    locale: Locale,
    sourceLang: TranslateLanguage,
    targetLang: TranslateLanguage,
    transcript: String,
    translatedText: String,
    isListening: Boolean,
    isTranslating: Boolean,
    voiceError: String?,
    onBack: () -> Unit,
    onClear: () -> Unit,
    onSwitchToText: () -> Unit,
    onInstantTranslate: () -> Unit,
    onStop: () -> Unit,
    onPickSource: () -> Unit,
    onPickTarget: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            color = colors.canvas,
            shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar: back arrow + overflow menu
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.tr_page_back),
                            tint = colors.textPrimary
                        )
                    }

                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.tr_page_more),
                                tint = colors.textPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = colors.dock
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tr_page_menu_clear_text), color = colors.textPrimary) },
                                onClick = {
                                    menuExpanded = false
                                    onClear()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tr_page_menu_switch_text), color = colors.textPrimary) },
                                onClick = {
                                    menuExpanded = false
                                    onSwitchToText()
                                }
                            )
                        }
                    }
                }

                // Transcript & waveform area
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = if (transcript.isBlank()) {
                            stringResource(R.string.tr_page_voice_prompt)
                        } else {
                            transcript
                        },
                        color = if (transcript.isBlank()) colors.textSecondary else colors.textPrimary,
                        fontSize = 28.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Light
                    )

                    if (voiceError != null) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = voiceError,
                            color = colors.danger,
                            fontSize = 14.sp
                        )
                    }

                    Spacer(Modifier.height(28.dp))

                    // Breathing audio waveform
                    if (isListening) {
                        VoiceWaveformBars(colors = colors)
                    }

                    if (translatedText.isNotEmpty() || isTranslating) {
                        Spacer(Modifier.height(24.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.divider)
                        )
                        Spacer(Modifier.height(18.dp))
                        StreamingTextWithCursor(
                            text = translatedText,
                            isStreaming = isTranslating,
                            textColor = colors.accent,
                            cursorColor = colors.accent
                        )
                    }
                }

                // Bottom-centered "Get instant translation" pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.chipContainer)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = AtomindPressIndication,
                                onClick = onInstantTranslate
                            )
                            .padding(horizontal = 20.dp, vertical = 11.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colors.chipContent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.tr_page_voice_instant),
                                color = colors.chipContent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Bottom dock: Source -> Target pills + pulsing Stop button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LanguageCapsule(
                    label = sourceLang.displayName(locale),
                    swapGeneration = 0,
                    colors = colors,
                    modifier = Modifier.weight(1f),
                    onClick = onPickSource
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                LanguageCapsule(
                    label = targetLang.displayName(locale),
                    swapGeneration = 0,
                    colors = colors,
                    modifier = Modifier.weight(1f),
                    onClick = onPickTarget
                )
            }

            Spacer(Modifier.height(22.dp))

            // Pulsing halo stop button
            val pulseTransition = rememberInfiniteTransition(label = "stop-pulse")
            val pulseScale by pulseTransition.animateFloat(
                initialValue = 1f,
                targetValue = if (isListening) 1.24f else 1f,
                animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
                label = "pulse-scale"
            )
            val pulseAlpha by pulseTransition.animateFloat(
                initialValue = if (isListening) 0.34f else 0f,
                targetValue = if (isListening) 0.08f else 0f,
                animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
                label = "pulse-alpha"
            )

            Box(
                modifier = Modifier.size(88.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .scale(pulseScale)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(colors.primaryFab)
                )
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(colors.primaryFab)
                        .border(2.dp, colors.textPrimary.copy(alpha = 0.2f), CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = AtomindCirclePressIndication,
                            onClick = onStop
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.tr_page_stop),
                        tint = colors.onPrimaryFab,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun VoiceWaveformBars(colors: TranslateColors) {
    val transition = rememberInfiniteTransition(label = "voice-waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "wave-phase"
    )
    val barCount = 9
    Row(
        modifier = Modifier.height(44.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until barCount) {
            val wave = ((sin(phase + i * 0.68f) + 1f) * 0.5f)
            val centerBias = 1f - kotlin.math.abs(i - (barCount - 1) / 2f) / (barCount / 2f)
            val heightDp: Dp = (10f + (wave * 24f + 8f) * (0.45f + centerBias * 0.55f)).dp
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(heightDp)
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = 0.55f + wave * 0.45f))
            )
        }
    }
}

/** Saved phrases sub-page faithfully aligned with reference frame-006. */
@Composable
private fun TranslateSavedView(
    colors: TranslateColors,
    locale: Locale,
    phrases: List<SavedPhrase>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onCopy: (SavedPhrase) -> Unit,
    onDelete: (SavedPhrase) -> Unit,
    onSelect: (SavedPhrase) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        // Top bar: Back + Refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.tr_page_back),
                    tint = colors.textPrimary
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.tr_page_refresh),
                    tint = colors.textPrimary
                )
            }
        }

        // Large editorial header matching frame-006
        Text(
            text = stringResource(R.string.tr_page_saved_title),
            color = colors.textPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
        )

        // Subtle banner row
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.dock)
                .padding(horizontal = 22.dp, vertical = 14.dp)
        ) {
            Text(
                text = if (phrases.isEmpty()) {
                    stringResource(R.string.tr_page_saved_banner_empty)
                } else {
                    stringResource(R.string.tr_page_saved_banner_count, phrases.size)
                },
                color = colors.textPrimary.copy(alpha = 0.88f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        if (phrases.isEmpty()) {
            // Empty state matching frame-006
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.tr_page_saved_empty_title),
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.tr_page_saved_empty_desc),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(phrases, key = { it.id }) { phrase ->
                    SavedPhraseCard(
                        phrase = phrase,
                        colors = colors,
                        locale = locale,
                        onClick = { onSelect(phrase) },
                        onCopy = { onCopy(phrase) },
                        onDelete = { onDelete(phrase) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedPhraseCard(
    phrase: SavedPhrase,
    colors: TranslateColors,
    locale: Locale,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val srcLabel = TranslateLanguage.findByCode(phrase.sourceLang)?.displayName(locale) ?: phrase.sourceLang
    val dstLabel = TranslateLanguage.findByCode(phrase.targetLang)?.displayName(locale) ?: phrase.targetLang

    Surface(
        color = colors.dock,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = AtomindPressIndication,
                onClick = onClick
            )
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.chipContainer)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "$srcLabel → $dstLabel",
                        color = colors.chipContent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.tr_page_copy),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.tr_page_delete),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = phrase.sourceText,
                color = colors.textPrimary,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = phrase.translatedText,
                color = colors.accent,
                fontSize = 15.sp,
                lineHeight = 21.sp
            )
        }
    }
}

@Composable
private fun LanguagePickerSheetContent(
    title: String,
    languages: List<TranslateLanguage>,
    selectedCode: String,
    colors: TranslateColors,
    locale: Locale,
    onSelect: (TranslateLanguage) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, languages) {
        if (query.isBlank()) languages else languages.filter { it.matchesQuery(query) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
    ) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 14.dp)
        )

        // Search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.canvas)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 15.sp),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.tr_page_lang_search_hint),
                                color = colors.textMuted,
                                fontSize = 15.sp
                            )
                        }
                        inner()
                    }
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { query = "" }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.tr_page_clear),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.tr_page_lang_no_results),
                    color = colors.textSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(filtered, key = { it.code }) { lang ->
                    val isSelected = lang.code.equals(selectedCode, ignoreCase = true)
                    val secondary = lang.secondaryName(locale)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) colors.chipContainer else Color.Transparent)
                            .clickable(onClick = { onSelect(lang) })
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = lang.displayName(locale),
                                color = if (isSelected) colors.chipContent else colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            if (secondary.isNotEmpty()) {
                                Text(
                                    text = secondary,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.chipContent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
