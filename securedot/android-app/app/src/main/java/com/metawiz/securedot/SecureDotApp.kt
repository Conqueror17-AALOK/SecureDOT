package com.metawiz.securedot

import android.app.Application
import com.metawiz.securedot.audio.HumanVoiceAlertPlayer
import com.metawiz.securedot.data.Analyzer
import com.metawiz.securedot.data.PreferencesStore
import com.metawiz.securedot.ml.MlKitExtractor
import com.metawiz.securedot.ml.OfflineAsrEngine
import com.metawiz.securedot.ml.TFLiteGatekeeper
import com.metawiz.securedot.ml.VoskAsrEngine
import com.metawiz.securedot.service.NotificationSignal
import com.metawiz.securedot.ui.components.DotState
import kotlinx.coroutines.flow.MutableStateFlow
import com.metawiz.securedot.security.Rules
import com.metawiz.securedot.security.SecurityEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SecureDotApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val notificationSignal = NotificationSignal()
    val manualSignal = MutableStateFlow(DotState.IDLE)

    lateinit var rules: Rules
        private set
    lateinit var engine: SecurityEngine
        private set
    lateinit var gatekeeper: TFLiteGatekeeper
        private set
    lateinit var mlKit: MlKitExtractor
        private set
    lateinit var asrEngine: OfflineAsrEngine
        private set
    lateinit var preferences: PreferencesStore
        private set
    lateinit var analyzer: Analyzer
        private set
    lateinit var voicePlayer: HumanVoiceAlertPlayer
        private set

    override fun onCreate() {
        super.onCreate()
        rules = Rules { filename -> assets.open(filename).bufferedReader().use { it.readText() } }
        engine = SecurityEngine(rules)
        gatekeeper = TFLiteGatekeeper(assets)
        mlKit = MlKitExtractor(this)
        asrEngine = VoskAsrEngine(filesDir.resolve("asr/vosk"))
        preferences = PreferencesStore(this)
        analyzer = Analyzer(engine, gatekeeper)
        voicePlayer = HumanVoiceAlertPlayer(this, appScope)

        // Warm up quantized TFLite gatekeeper off the main thread.
        appScope.launch(Dispatchers.IO) { gatekeeper.load() }
    }

    override fun onTerminate() {
        voicePlayer.stop()
        gatekeeper.close()
        super.onTerminate()
    }
}
