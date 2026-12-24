package com.metawiz.securedot.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalFocusManager
import com.metawiz.securedot.ui.strings.Labels
import com.metawiz.securedot.ui.strings.words
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.metawiz.securedot.SecureDotApp
import com.metawiz.securedot.audio.HumanVoiceAlertPlayer
import com.metawiz.securedot.data.Analyzer
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.PreferencesStore
import com.metawiz.securedot.data.Scan
import com.metawiz.securedot.ml.MlKitExtractor
import com.metawiz.securedot.ml.OfflineAsrEngine
import com.metawiz.securedot.ui.components.DotState
import com.metawiz.securedot.ui.components.SecureDot
import com.metawiz.securedot.ui.components.ExplainableResultCard
import com.metawiz.securedot.ui.components.dialCyberHelpline
import com.metawiz.securedot.ui.strings.LocalizedStrings
import com.metawiz.securedot.ui.theme.SignalColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ScanScreen(
    options: Options,
    analyzer: Analyzer,
    mlKit: MlKitExtractor,
    asrEngine: OfflineAsrEngine,
    preferences: PreferencesStore,
    voicePlayer: HumanVoiceAlertPlayer,
    initialText: String = "",
    initialImageUri: Uri? = null,
    initialAudioUri: Uri? = null,
    autoLaunchAudioPicker: Boolean = false,
    isShareMode: Boolean = false,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val copy = LocalizedStrings.forLang(options.lang)
    val playback by voicePlayer.state.collectAsState()

    var inputText by remember(initialText) { mutableStateOf(initialText) }
    var channel by remember { mutableStateOf("text") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Scan?>(null) }

    val labels = Labels(options.lang)
    val focus = LocalFocusManager.current
    val scroll = rememberScrollState()
    var viewing by remember { mutableStateOf(false) }
    fun editResult() {
        voicePlayer.stop()
        viewing = false
        result = null
    }
    BackHandler(enabled = viewing && !isShareMode) { editResult() }
    LaunchedEffect(viewing) { scroll.scrollTo(0) }

    var edited by remember { mutableStateOf(false) }
    val latestOptions by rememberUpdatedState(options)

    // Live Protection previews only what the user types into this scanner.
    // It never reads other apps, calls the server or increments history.
    val previewPending = edited && options.live && inputText.isNotBlank() && result == null
    LaunchedEffect(inputText, edited, options.live) {
        if (edited && options.live && inputText.isNotBlank()) {
            delay(550)
            result = analyzer.scan(inputText, channel, latestOptions, localOnly = true)
        }
    }

    suspend fun analyzeSelection(resolve: suspend () -> Pair<String, String>?) {
        if (isAnalyzing) return
        focus.clearFocus()
        edited = false
        result = null
        voicePlayer.stop()
        isAnalyzing = true
        statusNotice = null
        try {
            val (value, kind) = resolve() ?: return
            if (value.isBlank()) {
                statusNotice = options.lang.words("No readable content. Paste text to check it.", "टेक्स्ट नहीं मिला। जाँच के लिए टेक्स्ट पेस्ट करें।", "मजकूर सापडला नाही. तपासण्यासाठी मजकूर पेस्ट करा.")
                return
            }
            inputText = value.trim()
            channel = kind
            val scan = analyzer.scan(inputText, kind, latestOptions)
            result = scan
            preferences.recordScan(scan.type, scan.score, scan.source, scan.uncertain)
            viewing = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            statusNotice = options.lang.words("Check failed. Try again or paste text.", "जाँच नहीं हो सकी। फिर कोशिश करें या टेक्स्ट पेस्ट करें।", "तपासणी झाली नाही. पुन्हा प्रयत्न करा किंवा मजकूर पेस्ट करा.")
        } finally {
            isAnalyzing = false
        }
    }

    suspend fun runTextScan(raw: String, sourceChannel: String) =
        analyzeSelection { raw to sourceChannel }

    suspend fun runImageScan(uri: Uri, caption: String = "") = analyzeSelection {
        val extracted = mlKit.read(uri)
        if (extracted.isBlank()) {
            statusNotice = options.lang.words("No QR code or readable text found.", "QR कोड या टेक्स्ट नहीं मिला।", "QR कोड किंवा मजकूर सापडला नाही.")
            null
        } else {
            val combined = listOf(caption, extracted).filter { it.isNotBlank() }.joinToString("\n")
            combined to if (combined.contains("upi://pay", ignoreCase = true)) "qr" else "text"
        }
    }

    suspend fun runAudioScan(uri: Uri) = analyzeSelection {
        channel = "call"
        asrEngine.transcribe(uri).fold(
            onSuccess = { it to "call" },
            onFailure = { statusNotice = if (asrEngine.isReady) null else labels.unavailable; null }
        )
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { runImageScan(uri) }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { runAudioScan(uri) }
    }

    LaunchedEffect(initialText, initialImageUri, initialAudioUri, autoLaunchAudioPicker) {
        when {
            initialImageUri != null -> runImageScan(initialImageUri, initialText)
            initialAudioUri != null -> runAudioScan(initialAudioUri)
            initialText.isNotBlank() -> {
                val inferred = when {
                    initialText.contains("upi://pay", ignoreCase = true) -> "qr"
                    initialText.startsWith("http://", true) || initialText.startsWith("https://", true) -> "url"
                    else -> "text"
                }
                channel = inferred
                runTextScan(initialText, inferred)
            }
            autoLaunchAudioPicker -> {
                channel = "call"
                statusNotice = if (asrEngine.isReady) null else labels.unavailable
                if (asrEngine.isReady) audioPicker.launch("audio/*")
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { voicePlayer.stop() }
    }

    val signal = when {
        isAnalyzing || previewPending -> DotState.ANALYZING
        result?.threat == true -> DotState.DANGER
        result?.uncertain == true -> DotState.CAUTION
        else -> DotState.IDLE
    }
    val manualSignal = (context.applicationContext as SecureDotApp).manualSignal
    LifecycleResumeEffect(signal) {
        manualSignal.value = signal
        onPauseOrDispose { manualSignal.value = DotState.IDLE }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // Keep the mascot visible while scrolling a long warning or typing.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) {
            IconButton(
                onClick = { if (viewing && !isShareMode) editResult() else onBack() },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = labels.back,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = labels.scan,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (viewing) TextButton(onClick = ::editResult) {
                Text(labels.edit, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            SecureDot(signal, Modifier.size(68.dp))
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(scroll).padding(vertical = 8.dp),
        ) {
            if (!viewing) {
                if (isShareMode && initialText.isBlank() && initialImageUri == null && initialAudioUri == null) {
                    Text(
                        text = copy.shareEmptyHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Input card
                OutlinedTextField(
                    value = inputText,
                    enabled = !isAnalyzing,
                    onValueChange = {
                        inputText = it
                        channel = when {
                            it.contains("upi://pay", ignoreCase = true) -> "qr"
                            it.trimStart().startsWith("http://", true) || it.trimStart().startsWith("https://", true) -> "url"
                            else -> "text"
                        }
                        edited = true
                        result = null
                        statusNotice = null
                        voicePlayer.stop()
                    },
                    placeholder = {
                        Text(
                            text = copy.scannerHint,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Primary analyze button
                Button(
                    onClick = { scope.launch { runTextScan(inputText, channel) } },
                    enabled = !isAnalyzing && inputText.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalColors.SafeEmerald,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(copy.checkNowButton, style = MaterialTheme.typography.titleMedium)
                }

                // Secondary pickers (Image QR/OCR + Call Audio ASR)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        contentPadding = PaddingValues(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                        onClick = { imagePicker.launch("image/*") },
                        enabled = !isAnalyzing,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(copy.pickImageButton, style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        contentPadding = PaddingValues(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                        onClick = {
                            channel = "call"
                            statusNotice = if (asrEngine.isReady) null else labels.unavailable
                            if (asrEngine.isReady) audioPicker.launch("audio/*")
                        },
                        enabled = !isAnalyzing,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                    ) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(copy.pickAudioButton, style = MaterialTheme.typography.labelLarge)
                    }
                }

                // Analyzing Amber banner
                if (signal == DotState.ANALYZING) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (options.dark) SignalColors.AnalyzingContainerDark else SignalColors.AnalyzingContainerLight,
                        border = BorderStroke(2.dp, SignalColors.AnalyzingAmber),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            CircularProgressIndicator(
                                color = SignalColors.AnalyzingAmber,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp,
                            )
                            Column {
                                Text(
                                    text = copy.analyzingTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (options.dark) SignalColors.AnalyzingTextDark else SignalColors.AnalyzingTextLight,
                                )
                                Text(
                                    text = copy.analyzingSubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (options.dark) SignalColors.AnalyzingTextDark else SignalColors.AnalyzingTextLight,
                                )
                            }
                        }
                    }
                }

                // Honest ASR / OCR status notice
                statusNotice?.let { notice ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = SignalColors.AnalyzingAmber,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Result card
            result?.let { scan ->
                ExplainableResultCard(
                    scan = scan,
                    lang = options.lang,
                    copy = copy,
                    darkMode = options.dark,
                    playback = playback,
                    onToggleAudio = { voicePlayer.toggle(scan.type, it, scan.uncertain) },
                    onCall1930 = { dialCyberHelpline(context, options.lang) },
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
