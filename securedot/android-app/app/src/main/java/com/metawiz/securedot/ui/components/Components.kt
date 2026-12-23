package com.metawiz.securedot.ui.components

import android.content.Context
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
import androidx.compose.runtime.Composable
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

fun dialCyberHelpline(context: Context) {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:1930")).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "Call 1930 from a phone", android.widget.Toast.LENGTH_LONG).show()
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
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                        .background(accent.copy(alpha = .13f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(25.dp))
                }
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null,
                    Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(subtitle, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    onToggleAudio: () -> Unit,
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
    val statusIcon = when {
        isThreat -> Icons.Rounded.Warning
        isCaution -> Icons.Rounded.Info
        else -> Icons.Rounded.CheckCircle
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(2.dp, accent),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(18.dp),
        ) {
            // Traffic-light header banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = container,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(14.dp),
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(34.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleLarge,
                            color = headingColor,
                        )
                        if (!isCaution) Text(
                            text = LocalizedStrings.scamLabel(scan.type, lang),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = headingColor,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent,
                    ) {
                        Text(
                            text = "${scan.score}/100",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isThreat) Color.White else Color(0xFF141417),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Explanation paragraph
            Text(
                text = scan.explanation,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = listOfNotNull(scan.source, scan.gate).joinToString(" · ").replace('_', ' '),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Recorded or synthesized alert with playback progress
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Button(
                            onClick = onToggleAudio,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = if (isThreat) Color.White else Color(0xFF141417),
                            ),
                            modifier = Modifier.heightIn(min = 50.dp),
                        ) {
                            Icon(
                                imageVector = if (playback.playing) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (playback.playing) copy.stopListeningButton else copy.listenButton,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        WaveformBar(
                            playback = playback,
                            accentColor = accent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (playback.message.isNotBlank()) {
                        Text(
                            text = playback.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Red flags
            if (scan.reasons.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = copy.redFlagsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    scan.reasons.distinct().forEach { reason ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Flag,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .size(18.dp),
                            )
                            Text(
                                text = LocalizedStrings.flagLabel(reason, lang),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Safe actions
            if (scan.actions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = copy.safeActionsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    scan.actions.forEach { action ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = SignalColors.SafeEmerald,
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .size(18.dp),
                            )
                            Text(
                                text = action,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // One-tap Cybercrime Helpline 1930 (ACTION_DIAL only — user confirms call)
            Button(
                onClick = onCall1930,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isThreat) SignalColors.ThreatCrimson else MaterialTheme.colorScheme.secondary,
                    contentColor = if (isThreat) Color.White else MaterialTheme.colorScheme.onSecondary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = copy.call1930Button,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
