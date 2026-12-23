package com.metawiz.securedot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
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

private enum class Route { HOME, SCAN, SCAN_AUDIO, SETTINGS, PRIVACY, PROTECTION }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as SecureDotApp

        setContent {
            val loadedOptions by app.preferences.options.collectAsState(initial = null)
            val options = loadedOptions ?: return@setContent
            val modelState by app.gatekeeper.stateFlow.collectAsState()
            val scope = rememberCoroutineScope()
            val ready = protectionReady(options.mode)
            var route by remember { mutableStateOf(if (options.disclosed) Route.HOME else Route.PROTECTION) }
            var privacyReturnRoute by remember { mutableStateOf(Route.HOME) }

            BackHandler(enabled = route != Route.HOME) {
                route = if (route == Route.PRIVACY) privacyReturnRoute else Route.HOME
            }

            LaunchedEffect(options.dark) {
                val bars = if (options.dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            SecureDotTheme(darkMode = options.dark) {
                val insets = if (route == Route.HOME) Modifier else Modifier.safeDrawingPadding()
                Surface(modifier = Modifier.fillMaxSize().then(insets)) {
                    when (route) {
                        Route.PROTECTION -> ProtectionScreen(options, app.preferences) { route = Route.HOME }
                        Route.HOME -> HomeScreen(
                            options = options,
                            modelState = modelState,
                            asrReady = app.asrEngine.isReady,
                            ready = ready,
                            notificationState = app.notificationSignal.state.collectAsState().value,
                            onManageProtection = { route = Route.PROTECTION },
                            onToggleLive = { enabled ->
                                if (enabled && !ready) route = Route.PROTECTION
                                else scope.launch { app.preferences.protection(enabled) }
                            },
                            onOpenScan = { route = Route.SCAN },
                            onOpenAudioScan = { route = Route.SCAN_AUDIO },
                            onCycleLanguage = {
                                scope.launch {
                                    app.preferences.language(LocalizedStrings.nextLanguage(options.lang))
                                }
                            },
                            onOpenSettings = { route = Route.SETTINGS },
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
                            asrStatus = app.asrEngine.status,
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
            }
        }
    }
}
