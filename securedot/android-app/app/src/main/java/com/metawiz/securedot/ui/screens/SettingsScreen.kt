package com.metawiz.securedot.ui.screens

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
    asrStatus: String,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val copy = LocalizedStrings.forLang(options.lang)

    var baseUrl by remember(options.base) { mutableStateOf(options.base) }
    var remoteConfigUrl by remember(options.config) { mutableStateOf(options.config) }
    var healthStatus by remember { mutableStateOf<String?>(null) }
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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(26.dp))
            }
            Text(
                text = copy.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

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
                        onClick = {
                            val b = baseUrl.trim()
                            val r = remoteConfigUrl.trim()
                            if ((b.isEmpty() || validEndpoint(b)) && (r.isEmpty() || validEndpoint(r))) {
                                scope.launch {
                                    preferences.endpoints(b, r)
                                    healthStatus = "Endpoints saved locally."
                                }
                            } else {
                                healthStatus = "Use HTTPS URLs (or http://localhost / 10.0.2.2) without credentials or query params."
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
                        onClick = {
                            val b = baseUrl.trim()
                            val r = remoteConfigUrl.trim()
                            if (b.isEmpty() && r.isEmpty()) {
                                healthStatus = "Enter a Server Base URL or Remote Config URL first."
                                return@OutlinedButton
                            }
                            if ((b.isNotEmpty() && !validEndpoint(b)) || (r.isNotEmpty() && !validEndpoint(r))) {
                                healthStatus = "Invalid URL format."
                                return@OutlinedButton
                            }
                            testingHealth = true
                            scope.launch {
                                healthStatus = analyzer.health(options.copy(base = b, config = r))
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

        // Language picker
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
                Text(copy.languageSectionTitle, style = MaterialTheme.typography.titleMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf("mr" to "मराठी", "hi" to "हिन्दी", "en" to "English").forEach { (code, label) ->
                        val selected = options.lang == code
                        FilterChip(
                            selected = selected,
                            onClick = { scope.launch { preferences.language(code) } },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(vertical = 6.dp),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Appearance toggle (High-Contrast Daylight vs Dark Showcase)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(copy.appearanceSectionTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (options.dark) copy.darkShowcaseMode else copy.daylightMode,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = options.dark,
                    onCheckedChange = { enabled -> scope.launch { preferences.appearance(enabled) } },
                )
            }
        }

        // On-device model status
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(copy.modelStatusTitle, style = MaterialTheme.typography.titleMedium)
                Text("TFLite Gatekeeper: ${modelState.name}", style = MaterialTheme.typography.bodyMedium)
                Text("Offline ASR: $asrStatus", style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Privacy Guarantees & clear anonymized counts
        OutlinedButton(
            onClick = onOpenPrivacy,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp),
        ) {
            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(copy.privacyGuaranteesButton, style = MaterialTheme.typography.titleMedium)
        }

        TextButton(
            onClick = { scope.launch { preferences.clear() } },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = SignalColors.ThreatCrimson)
            Spacer(Modifier.width(8.dp))
            Text(copy.resetStatsButton, color = SignalColors.ThreatCrimson, style = MaterialTheme.typography.labelLarge)
        }

        Spacer(Modifier.height(12.dp))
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
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(26.dp))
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
