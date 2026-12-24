package com.metawiz.securedot.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.metawiz.securedot.ui.strings.Labels
import com.metawiz.securedot.ui.strings.words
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
import androidx.compose.ui.unit.dp
import com.metawiz.securedot.data.Analyzer
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.PreferencesStore
import com.metawiz.securedot.data.validEndpoint
import com.metawiz.securedot.ml.ModelState
import com.metawiz.securedot.ui.strings.LocalizedStrings
import com.metawiz.securedot.ui.theme.SignalColors
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    options: Options,
    analyzer: Analyzer,
    preferences: PreferencesStore,
    modelState: ModelState,
    asrReady: Boolean,
    onProtection: () -> Unit,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val copy = LocalizedStrings.forLang(options.lang)

    val lang = options.lang
    val labels = Labels(lang)
    var advanced by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var baseUrl by remember(options.base) { mutableStateOf(options.base) }
    var remoteConfigUrl by remember(options.config) { mutableStateOf(options.config) }
    var healthStatus by remember(lang) { mutableStateOf<String?>(null) }
    var testingHealth by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = Labels(options.lang).back, modifier = Modifier.size(26.dp))
            }
            Text(
                text = copy.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        ReadingOptions(options, preferences)
        Surface(shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth()) {
                SwitchRow(labels.night, options.dark) { scope.launch { preferences.appearance(it) } }
                HorizontalDivider()
                SettingsLink(copy.liveProtection, Icons.Rounded.Shield, onProtection)
                HorizontalDivider()
                SettingsLink(copy.privacyGuaranteesButton, Icons.Rounded.Lock, onOpenPrivacy)
            }
        }
        Surface(shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(copy.modelStatusTitle, style = MaterialTheme.typography.titleMedium)
                    val ready = lang.words("Ready", "तैयार", "सज्ज")
                    val state = when (modelState) {
                        ModelState.READY -> ready
                        ModelState.LOADING -> lang.words("Loading", "लोड हो रहा है", "लोड होत आहे")
                        ModelState.MISSING -> lang.words("Missing", "उपलब्ध नहीं", "उपलब्ध नाही")
                        ModelState.FAILED -> lang.words("Load failed", "लोड नहीं हुआ", "लोड झाले नाही")
                    }
                    Text("TFLite · $state")
                    Text(if (asrReady) "ASR · $ready" else labels.unavailable,
                        style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
                SettingsLink(copy.serverSectionTitle, Icons.Rounded.Dns, { advanced = !advanced }, advanced)
            }
        }
        if (advanced) {
            // Server URL config + /health test button
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Text(copy.serverSectionTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        when (options.lang) {
                            "mr" -> "ऑफलाइन तपासणीसाठी दोन्ही पत्ते रिकामे ठेवा. सर्व्हरला वैयक्तिक तपशील लपवलेला मजकूर आणि वेबसाइटची नावे पाठवली जातात."
                            "hi" -> "ऑफ़लाइन जाँच के लिए दोनों पते खाली रखें। सर्वर को निजी विवरण छिपाकर संदेश और वेबसाइट के नाम भेजे जाते हैं।"
                            else -> "Leave both blank for offline checks. A configured server receives masked text and website names. Remote config overrides the server address."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text(copy.baseUrlLabel) },
                        placeholder = { Text("https://your-tunnel.trycloudflare.com") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = remoteConfigUrl,
                        onValueChange = { remoteConfigUrl = it },
                        label = { Text(copy.remoteConfigLabel) },
                        placeholder = { Text("https://example.com/securedot-config.json") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Button(
                            contentPadding = PaddingValues(8.dp),
                            onClick = {
                                val b = baseUrl.trim()
                                val r = remoteConfigUrl.trim()
                                if ((b.isEmpty() || validEndpoint(b)) && (r.isEmpty() || validEndpoint(r))) {
                                    scope.launch {
                                        preferences.endpoints(b, r)
                                        healthStatus = lang.words("Saved on this device.", "सेव हो गया।", "जतन केले.")
                                    }
                                } else {
                                    healthStatus = lang.words("Use HTTPS without credentials or query parameters.", "बिना लॉगिन या क्वेरी वाला HTTPS पता दें।", "लॉगिन किंवा क्वेरी नसलेला HTTPS पत्ता द्या.")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalColors.SafeEmerald,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp),
                        ) {
                            Text(copy.saveEndpoints, style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            contentPadding = PaddingValues(8.dp),
                            onClick = {
                                val b = baseUrl.trim()
                                val r = remoteConfigUrl.trim()
                                if (b.isEmpty() && r.isEmpty()) {
                                    healthStatus = lang.words("Enter a server or config URL.", "सर्वर या कॉन्फ़िग URL दें।", "सर्व्हर किंवा कॉन्फिग URL द्या.")
                                    return@OutlinedButton
                                }
                                if ((b.isNotEmpty() && !validEndpoint(b)) || (r.isNotEmpty() && !validEndpoint(r))) {
                                    healthStatus = lang.words("Invalid URL.", "गलत URL।", "चुकीचा URL.")
                                    return@OutlinedButton
                                }
                                testingHealth = true
                                scope.launch {
                                    val status = analyzer.health(options.copy(base = b, config = r))
                                    healthStatus = when {
                                        status.startsWith("Connection failed") -> lang.words(status, "कनेक्शन विफल। ऑफ़लाइन जाँच उपलब्ध है।", "जोडणी अयशस्वी. ऑफलाइन तपासणी उपलब्ध आहे.")
                                        status.endsWith("rules fallback") -> lang.words(status, "जुड़ा है · नियम आधारित जाँच", "जोडले · नियमांवर आधारित तपासणी")
                                        else -> status.replace("Connected", lang.words("Connected", "जुड़ा है", "जोडले"))
                                    }
                                    testingHealth = false
                                }
                            },
                            enabled = !testingHealth,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp),
                        ) {
                            if (testingHealth) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text(copy.testHealth, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    healthStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        TextButton(onClick = { clearing = true }, modifier = Modifier.fillMaxWidth()) {
            Text(copy.resetStatsButton, color = MaterialTheme.colorScheme.error)
        }
        if (clearing) AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text(labels.clear) },
            text = { Text(labels.confirmClear) },
            confirmButton = { TextButton(onClick = {
                clearing = false
                scope.launch { preferences.clear() }
            }) { Text(copy.resetStatsButton, color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { clearing = false }) {
                Text(labels.back, color = MaterialTheme.colorScheme.onSurface)
            } }
        )
    }
}

@Composable
private fun SettingsLink(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
                         click: () -> Unit, expanded: Boolean? = null) {
    Surface(onClick = click) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(when (expanded) {
                true -> Icons.Rounded.ExpandLess
                false -> Icons.Rounded.ExpandMore
                null -> Icons.Rounded.ChevronRight
            }, null)
        }
    }
}

@Composable
internal fun SwitchRow(label: String, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = change)
        .padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked = enabled, onCheckedChange = null)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadingOptions(options: Options, preferences: PreferencesStore) {
    val scope = rememberCoroutineScope()
    Surface(shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
                Text(LocalizedStrings.forLang(options.lang).languageSectionTitle, style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("mr" to "मराठी", "hi" to "हिन्दी", "en" to "English").forEach { (code, label) ->
                        FilterChip(selected = options.lang == code,
                            onClick = { scope.launch { preferences.language(code) } },
                            label = { Text(label) })
                    }
                }
            }
            HorizontalDivider()
            SwitchRow(Labels(options.lang).large, options.largeText) { scope.launch { preferences.largeText(it) } }
        }
    }
}

@Composable
fun PrivacyGuaranteesScreen(
    options: Options,
    onBack: () -> Unit,
) {
    val copy = LocalizedStrings.forLang(options.lang)
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = Labels(options.lang).back, modifier = Modifier.size(26.dp))
            }
            Text(
                text = copy.privacyTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (options.dark) SignalColors.SafeContainerDark else SignalColors.SafeContainerLight,
            border = BorderStroke(1.5.dp, SignalColors.SafeEmerald),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = SignalColors.SafeEmerald,
                    modifier = Modifier.size(30.dp),
                )
                Text(
                    text = copy.privacyPill,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (options.dark) SignalColors.SafeTextDark else SignalColors.SafeTextLight,
                )
            }
        }

        copy.privacyBullets.forEach { bullet ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SignalColors.SafeEmerald,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(22.dp),
                    )
                    Text(
                        text = bullet,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}
