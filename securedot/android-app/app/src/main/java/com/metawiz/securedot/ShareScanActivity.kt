package com.metawiz.securedot

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.metawiz.securedot.ui.screens.ScanScreen
import com.metawiz.securedot.ui.theme.SecureDotTheme

private data class SharedPayload(
    val text: String = "",
    val imageUri: Uri? = null,
    val audioUri: Uri? = null,
)

/**
 * Handles Android share-sheet intents (ACTION_SEND) for text, URLs, images (QR / screenshots), and audio.
 * Works completely standalone without Accessibility permission.
 */
class ShareScanActivity : ComponentActivity() {
    private val payloadState = mutableStateOf(SharedPayload())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        payloadState.value = extractPayload(intent)
        val app = application as SecureDotApp

        setContent {
            val loadedOptions by app.preferences.options.collectAsState(initial = null)
            val options = loadedOptions ?: return@setContent
            val payload by payloadState

            LaunchedEffect(options.dark) {
                val bars = if (options.dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            SecureDotTheme(darkMode = options.dark, largeText = options.largeText) {
                key(payload) {
                    Surface(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                        ScanScreen(
                            options = options,
                            analyzer = app.analyzer,
                            mlKit = app.mlKit,
                            asrEngine = app.asrEngine,
                            preferences = app.preferences,
                            voicePlayer = app.voicePlayer,
                            initialText = payload.text,
                            initialImageUri = payload.imageUri,
                            initialAudioUri = payload.audioUri,
                            isShareMode = true,
                            onBack = { finish() },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        payloadState.value = extractPayload(intent)
    }

    private fun extractPayload(intent: Intent?): SharedPayload {
        if (intent?.action != Intent.ACTION_SEND) return SharedPayload()
        val mime = intent.type.orEmpty()
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        return when {
            mime.startsWith("image/") && streamUri != null -> SharedPayload(text = sharedText, imageUri = streamUri)
            mime.startsWith("audio/") && streamUri != null -> SharedPayload(text = sharedText, audioUri = streamUri)
            else -> SharedPayload(text = sharedText)
        }
    }
}
