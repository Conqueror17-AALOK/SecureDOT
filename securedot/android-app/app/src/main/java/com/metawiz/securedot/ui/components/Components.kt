package com.metawiz.securedot.ui.components

import android.content.Context
import com.metawiz.securedot.ui.strings.words
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.metawiz.securedot.ui.strings.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metawiz.securedot.audio.Playback
import com.metawiz.securedot.data.Scan
import com.metawiz.securedot.ui.strings.LocalizedStrings
import com.metawiz.securedot.ui.strings.UiCopy
import com.metawiz.securedot.ui.theme.SignalColors
import kotlin.math.abs
import kotlin.math.sin

fun dialCyberHelpline(context: Context, lang: String = "en") {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:1930")).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, lang.words("Call 1930 from a phone", "फ़ोन से 1930 डायल करें", "फोनवरून 1930 डायल करा"), android.widget.Toast.LENGTH_LONG).show()
    }
}

@Composable
fun ActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxHeight(),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 14.dp).heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(34.dp).background(accent.copy(alpha = .11f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(23.dp))
            }
            Text(title, Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$title. $subtitle" },
                style = MaterialTheme.typography.labelLarge)
            if (LocalDensity.current.fontScale <= 1.1f) Icon(Icons.Rounded.ChevronRight, null,
                Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun WaveformBar(playback: Playback, accentColor: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "phase",
    )
    val bars = 18
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(34.dp),
    ) {
        repeat(bars) { i ->
            val progressIndex = (playback.progress * bars).toInt()
            val heightFraction = if (playback.playing) {
                0.3f + 0.7f * abs(sin(phase + i * 0.55f))
            } else {
                0.22f + 0.18f * abs(sin(i * 0.7f))
            }
            val barColor = if (playback.playing && i <= progressIndex) accentColor
            else accentColor.copy(alpha = if (playback.playing) 0.45f else 0.25f)
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((30f * heightFraction).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor),
            )
        }
    }
}

@Composable
fun ExplainableResultCard(
    scan: Scan,
    lang: String,
    copy: UiCopy,
    darkMode: Boolean,
    playback: Playback,
    onToggleAudio: (String) -> Unit,
    onCall1930: () -> Unit,
) {
    val isThreat = scan.threat
    val isCaution = !isThreat && scan.uncertain

    val accent = when {
        isThreat -> SignalColors.ThreatCrimson
        isCaution -> SignalColors.AnalyzingAmber
        else -> SignalColors.SafeEmerald
    }
    val container = when {
        isThreat && darkMode -> SignalColors.ThreatContainerDark
        isThreat -> SignalColors.ThreatContainerLight
        isCaution && darkMode -> SignalColors.AnalyzingContainerDark
        isCaution -> SignalColors.AnalyzingContainerLight
        darkMode -> SignalColors.SafeContainerDark
        else -> SignalColors.SafeContainerLight
    }
    val headingColor = when {
        isThreat && darkMode -> SignalColors.ThreatTextDark
        isThreat -> SignalColors.ThreatTextLight
        isCaution && darkMode -> SignalColors.AnalyzingTextDark
        isCaution -> SignalColors.AnalyzingTextLight
        darkMode -> SignalColors.SafeTextDark
        else -> SignalColors.SafeTextLight
    }
    val titleText = when {
        isThreat -> copy.threatTitle
        isCaution -> copy.cautionTitle
        else -> copy.safeTitle
    }
    val labels = Labels(lang)
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val shape = RoundedCornerShape(20.dp)
    var spoken by remember(lang) { mutableStateOf(lang) }
    var choosing by remember { mutableStateOf(false) }
    val score = remember(scan) { Animatable(0f) }
    LaunchedEffect(scan) { score.animateTo(scan.score.coerceIn(0, 100).toFloat(), tween(850)) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = shape, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.size((148 * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)).dp)
                    .clearAndSetSemantics {
                        contentDescription = "${labels.risk} ${scan.score}/100"
                        liveRegion = LiveRegionMode.Polite
                    }, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { score.value / 100f }, modifier = Modifier.fillMaxSize(),
                        color = accent, strokeWidth = 12.dp, trackColor = accent.copy(alpha = .15f),
                        strokeCap = StrokeCap.Round)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(score.value.toInt().toString(), color = headingColor, style = type.headlineLarge,
                            fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Black)
                        Text("/100", color = colors.onSurfaceVariant, style = type.titleMedium)
                    }
                }
                if (isThreat) Surface(shape = RoundedCornerShape(16.dp), color = container) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, tint = headingColor)
                        Spacer(Modifier.width(8.dp))
                        Text(LocalizedStrings.scamLabel(scan.type, lang), style = type.titleMedium, color = headingColor)
                    }
                }
                Text(titleText, style = type.titleLarge, color = headingColor, textAlign = TextAlign.Center)
                Text(scan.explanation, style = type.bodyMedium, textAlign = TextAlign.Center)
            }
        }
        Surface(shape = shape, shadowElevation = 2.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(labels.voice, Modifier.weight(1f), style = type.labelLarge)
                    Box {
                        TextButton(onClick = { choosing = true }, enabled = !playback.playing) {
                            Text(LocalizedStrings.languageDisplayName(spoken), color = colors.onPrimaryContainer)
                            Icon(Icons.Rounded.ExpandMore, null, tint = colors.onPrimaryContainer)
                        }
                        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                            listOf("en", "hi", "mr").forEach { code ->
                                DropdownMenuItem(text = { Text(LocalizedStrings.languageDisplayName(code)) },
                                    onClick = { spoken = code; choosing = false })
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Button(onClick = { onToggleAudio(spoken) },
                        colors = ButtonDefaults.buttonColors(containerColor = if (darkMode) colors.primary else Color(0xFF007853),
                            contentColor = if (darkMode) colors.onPrimary else Color.White)) {
                        Icon(if (playback.playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (playback.playing) copy.stopListeningButton else copy.listenButton)
                    }
                    WaveformBar(playback, colors.primary, Modifier.weight(1f))
                }
                if (playback.message.isNotBlank()) Text(playback.message, style = type.bodyMedium)
            }
        }
        if (scan.reasons.isNotEmpty()) Details(copy.redFlagsTitle, Icons.Rounded.Info, headingColor,
            scan.reasons.distinct().map { LocalizedStrings.flagLabel(it, lang) })
        if (scan.actions.isNotEmpty()) Details(copy.safeActionsTitle, Icons.Rounded.VerifiedUser,
            colors.onPrimaryContainer, scan.actions.map { localizedAction(it, lang) })
        if (isThreat || isCaution) {
            Button(onClick = onCall1930, shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SignalColors.ThreatCrimson, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Icon(Icons.Rounded.Call, null)
                Spacer(Modifier.width(10.dp))
                Text(copy.call1930Button, style = type.titleMedium)
            }
        }
    }
}

@Composable
private fun Details(title: String, icon: ImageVector, tint: Color, items: List<String>) {
    var expanded by remember(items) { mutableStateOf(false) }
    Surface(onClick = { expanded = !expanded }, shape = RoundedCornerShape(16.dp), shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, null, tint = tint)
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
            }
            AnimatedVisibility(expanded) {
                Column {
                    items.forEach { Text("•  $it", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}
