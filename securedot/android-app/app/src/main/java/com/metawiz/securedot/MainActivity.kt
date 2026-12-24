package com.metawiz.securedot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.metawiz.securedot.ui.strings.Labels
import com.metawiz.securedot.ui.screens.ActivityScreen
import com.metawiz.securedot.ui.screens.Intro
import androidx.compose.ui.Modifier
import com.metawiz.securedot.ui.screens.HomeScreen
import com.metawiz.securedot.ui.screens.ProtectionScreen
import com.metawiz.securedot.ui.screens.protectionReady
import com.metawiz.securedot.ui.screens.PrivacyGuaranteesScreen
import com.metawiz.securedot.ui.screens.ScanScreen
import com.metawiz.securedot.ui.screens.SettingsScreen
import com.metawiz.securedot.ui.strings.LocalizedStrings
import com.metawiz.securedot.ui.theme.SecureDotTheme
import kotlinx.coroutines.launch

private enum class Route { HOME, SCAN, SCAN_AUDIO, ACTIVITY, SETTINGS, PRIVACY, PROTECTION }

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as SecureDotApp

        setContent {
            val loadedOptions by app.preferences.options.collectAsState(initial = null)
            val options = loadedOptions ?: return@setContent
            val modelState by app.gatekeeper.stateFlow.collectAsState()
            val scope = rememberCoroutineScope()
            val ready = protectionReady(options.mode)
            var route by rememberSaveable { mutableStateOf(if (options.disclosed) Route.HOME else Route.PROTECTION) }
            var privacyReturnRoute by rememberSaveable { mutableStateOf(Route.HOME) }

            var intro by rememberSaveable {
                mutableStateOf(savedInstanceState == null && android.animation.ValueAnimator.areAnimatorsEnabled())
            }
            var protectionReturn by rememberSaveable { mutableStateOf(Route.HOME) }
            fun openProtection() {
                protectionReturn = route
                route = Route.PROTECTION
            }

            BackHandler(enabled = route != Route.HOME) {
                route = when (route) {
                    Route.PRIVACY -> privacyReturnRoute
                    Route.PROTECTION -> protectionReturn
                    else -> Route.HOME
                }
            }

            LaunchedEffect(options.dark) {
                val bars = if (options.dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            SecureDotTheme(options.dark, options.largeText) {
                val colors = MaterialTheme.colorScheme
                val labels = Labels(options.lang)
                val selected = if (route == Route.SCAN_AUDIO) Route.SCAN else route
                if (intro) {
                    Intro { intro = false }
                    return@SecureDotTheme
                }
                Column(Modifier.fillMaxSize().background(colors.background)) {
                    val insets = if (route == Route.HOME) Modifier else Modifier
                        .background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.background),
                            endY = with(androidx.compose.ui.platform.LocalDensity.current) { 290.dp.toPx() }))
                        .safeDrawingPadding()
                    Box(Modifier.fillMaxWidth().weight(1f).then(insets)) {
                        when (route) {
                            Route.PROTECTION -> ProtectionScreen(options, app.preferences) { route = protectionReturn }
                            Route.ACTIVITY -> ActivityScreen(options) { route = Route.SCAN }
                            Route.HOME -> HomeScreen(
                                options = options,
                                ready = ready,
                                notificationState = app.notificationSignal.state.collectAsState().value,
                                onManageProtection = ::openProtection,
                                onToggleLive = { enabled ->
                                    if (enabled && !ready) openProtection()
                                    else scope.launch { app.preferences.protection(enabled) }
                                },
                                onOpenScan = { route = Route.SCAN },
                                onOpenAudioScan = { route = Route.SCAN_AUDIO },
                                onCycleLanguage = {
                                    scope.launch {
                                        app.preferences.language(LocalizedStrings.nextLanguage(options.lang))
                                    }
                                },
                                onActivity = { route = Route.ACTIVITY },
                                onOpenPrivacy = {
                                    privacyReturnRoute = Route.HOME
                                    route = Route.PRIVACY
                                },
                            )

                            Route.SCAN, Route.SCAN_AUDIO -> ScanScreen(
                                options = options,
                                analyzer = app.analyzer,
                                mlKit = app.mlKit,
                                asrEngine = app.asrEngine,
                                preferences = app.preferences,
                                voicePlayer = app.voicePlayer,
                                autoLaunchAudioPicker = route == Route.SCAN_AUDIO,
                                isShareMode = false,
                                onBack = { route = Route.HOME },
                            )

                            Route.SETTINGS -> SettingsScreen(
                                options = options,
                                analyzer = app.analyzer,
                                preferences = app.preferences,
                                modelState = modelState,
                                asrReady = app.asrEngine.isReady,
                                onProtection = ::openProtection,
                                onBack = { route = Route.HOME },
                                onOpenPrivacy = {
                                    privacyReturnRoute = Route.SETTINGS
                                    route = Route.PRIVACY
                                },
                            )

                            Route.PRIVACY -> PrivacyGuaranteesScreen(
                                options = options,
                                onBack = { route = privacyReturnRoute },
                            )
                        }
                    }
                    if (route != Route.PROTECTION && route != Route.PRIVACY &&
                        !WindowInsets.isImeVisible) {
                        val tabs = listOf(
                            Triple(Route.HOME, labels.home, Icons.Rounded.Home),
                            Triple(Route.SCAN, labels.scan, Icons.Rounded.QrCodeScanner),
                            Triple(Route.ACTIVITY, labels.activity, Icons.Rounded.History),
                            Triple(Route.SETTINGS, LocalizedStrings.forLang(options.lang).settingsTitle, Icons.Rounded.Settings),
                        )
                        HorizontalDivider()
                        NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
                            tabs.forEach { (target, name, icon) ->
                                NavigationBarItem(selected = selected == target,
                                    onClick = { if (selected != target) route = target },
                                    icon = { Icon(icon, null) },
                                    label = { Text(name, textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = colors.primaryContainer,
                                        selectedIconColor = colors.onPrimaryContainer,
                                        selectedTextColor = colors.onPrimaryContainer))
                            }
                        }
                    }
                }
            }
        }
    }
}
