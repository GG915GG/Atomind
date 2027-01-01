package com.atomind.chat

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import com.atomind.chat.data.store.SettingsStore
import com.atomind.chat.ui.chat.ChatScreen
import com.atomind.chat.ui.common.LocalAtomSpinAlways
import com.atomind.chat.ui.common.LocalHapticsEnabled
import com.atomind.chat.ui.common.ThinkingAtomIcon
import com.atomind.chat.ui.design.AtomindMotion
import com.atomind.chat.ui.design.AtomindPressIndication
import com.atomind.chat.ui.design.ProvideAtomClock
import com.atomind.chat.ui.onboarding.OnboardingScreen
import com.atomind.chat.ui.onboarding.OnboardingReturnBubble
import com.atomind.chat.ui.rp.RpLibraryScreen
import com.atomind.chat.ui.translate.TranslateScreen
import com.atomind.chat.data.translate.TranslateTarget
import com.atomind.chat.data.translate.streamTranslate
import kotlinx.coroutines.launch
import com.atomind.chat.ui.settings.AboutScreen
import com.atomind.chat.ui.settings.AppearanceScreen
import com.atomind.chat.ui.settings.ChatSettingsScreen
import com.atomind.chat.ui.settings.LanguageScreen
import com.atomind.chat.ui.settings.LlmProvidersScreen
import com.atomind.chat.ui.settings.MemoryScreen
import com.atomind.chat.ui.settings.ProviderEditScreen
import com.atomind.chat.ui.settings.ProvidersScreen
import com.atomind.chat.ui.settings.AsrSettingsScreen
import com.atomind.chat.ui.settings.ProfileScreen
import com.atomind.chat.ui.settings.SandboxScreen
import com.atomind.chat.ui.settings.SearchSettingsScreen
import com.atomind.chat.ui.settings.SettingsScreen
import com.atomind.chat.ui.settings.SkillsScreen
import com.atomind.chat.ui.settings.SystemPromptsScreen
import com.atomind.chat.ui.settings.TtsSettingsScreen
import com.atomind.chat.ui.theme.AccentKey
import com.atomind.chat.ui.theme.AtomindTheme
import com.atomind.chat.ui.theme.DesignStyle
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.ThemeMode
import com.atomind.chat.vm.AppViewModel
import com.atomind.chat.vm.Screen
import kotlinx.coroutines.delay
import rikka.shizuku.Shizuku
import android.content.pm.PackageManager

private fun screenDepth(screen: Screen): Int = when (screen) {
    Screen.Onboarding -> 0
    Screen.Chat -> 1
        Screen.Settings, Screen.About -> 2
        Screen.Providers, Screen.SystemPrompts, Screen.ChatSettings, Screen.Memory, Screen.Skills, Screen.Appearance, Screen.Language,
        Screen.Sandbox, Screen.Modules, Screen.Translate, Screen.RpLibrary, is Screen.Profile -> 3
    Screen.LlmProviders, Screen.TtsProviders, Screen.AsrProviders, Screen.SearchProviders -> 4
    is Screen.ProviderEdit -> 5
}

class MainActivity : AppCompatActivity() {

    private val viewModel: AppViewModel by lazy {
        ViewModelProvider(this)[AppViewModel::class.java]
    }
    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == com.atomind.chat.data.sandbox.ShizukuShell.DEFAULT_REQUEST_CODE) {
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            viewModel.toast(if (granted) "Shizuku 授权成功，宿主机 Shell 已就绪" else "Shizuku 授权被拒绝")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val saved = SettingsStore(application).get()
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val dark = when (ThemeMode.fromKey(saved.themeMode.lowercase())) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> systemDark
        }
        val style = DesignStyle.fromKey(saved.designStyle)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val bgColor = when {
            style == DesignStyle.AURORA && dark -> AndroidColor.BLACK
            style == DesignStyle.AURORA && !dark -> AndroidColor.rgb(0xF6, 0xF8, 0xFC)
            style == DesignStyle.WARM && dark -> AndroidColor.rgb(0x0B, 0x0B, 0x0B)
            else -> AndroidColor.rgb(0xFA, 0xF9, 0xF5)
        }
        window.setBackgroundDrawable(ColorDrawable(bgColor))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bestMode = display?.supportedModes?.maxByOrNull { it.refreshRate }
            if (bestMode != null) {
                window.attributes =
                    window.attributes.apply { preferredDisplayModeId = bestMode.modeId }
            }
        }
        setContent { AtomindRoot(viewModel) }
        runCatching { Shizuku.addRequestPermissionResultListener(shizukuPermissionListener) }
    }

    override fun onDestroy() {
        runCatching { Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener) }
        super.onDestroy()
    }
}

@Composable
private fun AtomindRoot(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    val style = remember(state.settings.designStyle) { DesignStyle.fromKey(state.settings.designStyle) }
    val accent = remember(state.settings.accent) { AccentKey.fromKey(state.settings.accent) }
    val mode = remember(state.settings.themeMode) { ThemeMode.fromKey(state.settings.themeMode) }

    ProvideAtomClock {
        AtomindTheme(
            style = style,
            mode = mode,
            accent = accent,
            pureBlack = state.settings.pureBlack
        ) {
            CompositionLocalProvider(
                LocalHapticsEnabled provides state.settings.hapticFeedback,
                LocalAtomSpinAlways provides state.settings.atomSpinAlways,
                LocalIndication provides AtomindPressIndication
            ) {
                val palette = LocalAtomindPalette.current
                val view = LocalView.current
                SideEffect {
                    val activity = view.context as? Activity ?: return@SideEffect
                    val controller = WindowCompat.getInsetsController(activity.window, view)
                    controller.isAppearanceLightStatusBars = !palette.isDark
                    controller.isAppearanceLightNavigationBars = !palette.isDark
                }

                BackHandler(
                    enabled = state.screen != Screen.Chat && state.screen != Screen.Onboarding
                ) { vm.back() }

                var splashMinDone by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    delay(620)
                    splashMinDone = true
                }
                val ready = state.booted && splashMinDone

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = palette.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = if (!ready) null else state.screen,
                        transitionSpec = {
                            val from = initialState
                            val to = targetState
                            when {
                                from == null || to == null -> AtomindMotion.rootFadeTransform()
                                from == Screen.Onboarding || to == Screen.Onboarding -> AtomindMotion.rootFadeTransform()
                                screenDepth(to) > screenDepth(from) -> AtomindMotion.forwardNavTransform()
                                screenDepth(to) < screenDepth(from) -> AtomindMotion.backNavTransform()
                                else -> AtomindMotion.rootFadeTransform()
                            }
                        },
                        label = "atomind-screen"
                    ) { screen ->
                        if (screen == null) {
                            BootSplash()
                        } else {
                            when (screen) {
                                Screen.Chat -> ChatScreen(vm, state)
                                Screen.Onboarding -> OnboardingScreen(vm, state)
            Screen.Settings -> SettingsScreen(vm, state)
            Screen.Appearance -> AppearanceScreen(vm, state)
                                Screen.Language -> LanguageScreen(vm, state)
                                Screen.Providers -> ProvidersScreen(vm, state)
                                Screen.LlmProviders -> LlmProvidersScreen(vm, state)
                                Screen.TtsProviders -> TtsSettingsScreen(vm, state)
                                Screen.AsrProviders -> AsrSettingsScreen(vm, state)
                                Screen.SearchProviders -> SearchSettingsScreen(vm, state)
                                Screen.ChatSettings -> ChatSettingsScreen(vm, state)
                                Screen.Memory -> MemoryScreen(vm, state)
                                Screen.Skills -> SkillsScreen(
                                    skills = state.skills,
                                    onBack = { vm.back() },
                                    onToggle = { id, enabled -> vm.setSkillEnabled(id, enabled) },
                                    onSave = { vm.saveSkill(it) },
                                    onDelete = { vm.deleteSkill(it) },
                                    onImportMarkdown = { raw, name -> vm.importSkillMarkdown(raw, name) }
                                )
                                Screen.Sandbox -> SandboxScreen(vm, state)
                                Screen.Modules -> com.atomind.chat.ui.settings.ModulesScreen(vm, state)
                                Screen.Translate -> {
                                    val scope = androidx.compose.runtime.rememberCoroutineScope()
                                    val provider = state.conversationProvider ?: state.settings.providers.firstOrNull()
                                    val model = state.currentModel ?: provider?.let { state.modelsByProvider[it.id]?.firstOrNull() }
                                    TranslateScreen(
                                        onBack = { vm.back() },
                                        phrasebook = vm.translatePhrasebook,
                                        modelBadgeText = model?.displayName?.ifBlank { model.id },
                                        onTranslate = { text, sourceLang, targetLang, onDelta, onDone, onError ->
                                            if (provider == null || model == null) {
                                                onError("请先配置并选择一个模型")
                                                return@TranslateScreen {}
                                            }
                                            val target = when (targetLang.code) {
                                                "en" -> TranslateTarget.EN
                                                "ja" -> TranslateTarget.JA
                                                "zh-CN", "zh-TW" -> TranslateTarget.ZH
                                                else -> TranslateTarget.AUTO
                                            }
                                            val job = scope.launch {
                                                val acc = StringBuilder()
                                                try {
                                                    streamTranslate(provider, model, text, target).collect { d ->
                                                        acc.append(d)
                                                        onDelta(d)
                                                    }
                                                    onDone(acc.toString())
                                                } catch (e: kotlinx.coroutines.CancellationException) {
                                                    throw e
                                                } catch (e: Throwable) {
                                                    onError(e.message ?: "Translation failed")
                                                }
                                            }
                                            ({ job.cancel() })
                                        }
                                    )
                                }
                                Screen.RpLibrary -> RpLibraryScreen(
                                    cards = state.rpCards,
                                    worldBooks = state.rpWorldBooks,
                                    rpSummaries = state.rpSummaries,
                                    onBack = { vm.back() },
                                    onStartChat = { vm.startChatWithRpCard(it) },
                                    onOpenConversation = { vm.openConversation(it) },
                                    onDeleteConversation = { vm.deleteConversation(it) },
                                    onCardParsed = { parsed, fileName -> vm.importParsedRpCard(parsed, fileName) },
                                    onWorldBookParsed = { book, fileName -> vm.importParsedWorldBook(book, fileName) },
                                    onSaveCard = { vm.saveRpCard(it) },
                                    onDeleteCard = { vm.deleteRpCard(it) },
                                    onSaveWorldBook = { vm.saveRpWorldBook(it) },
                                    onDeleteWorldBook = { vm.deleteRpWorldBook(it) }
                                )
                                is Screen.Profile -> ProfileScreen(vm, state)
                                is Screen.ProviderEdit -> ProviderEditScreen(vm, state, screen.config, screen.isNew)
                                Screen.SystemPrompts -> SystemPromptsScreen(vm, state)
                                Screen.About -> AboutScreen(vm, state)
                            }
                        }
                    }
                    OnboardingReturnBubble(
                        visible = ready && state.onboardingReturnVisible && state.screen != Screen.Onboarding,
                        onReturn = { vm.returnToOnboarding() },
                        onDismiss = { vm.dismissOnboardingReturnBubble() }
                    )
                    }
                }
            }
        }
    }
}

@Composable
private fun BootSplash() {
    val palette = LocalAtomindPalette.current
    val scale = remember { Animatable(0.90f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(280, easing = AtomindMotion.EmphasizedDecelerate))
        scale.animateTo(1f, AtomindMotion.spatialGentle())
    }
    Box(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                this.alpha = alpha.value
                scaleX = scale.value
                scaleY = scale.value
            }
        ) {
            ThinkingAtomIcon(
                thinking = true,
                hero = true,
                tint = palette.textPrimary,
                size = 72.dp,
                dotColor = palette.accent,
                nucleusColor = palette.accent,
                orbitGapColor = palette.background
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary
            )
        }
    }
}
