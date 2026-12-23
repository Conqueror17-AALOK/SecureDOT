package com.metawiz.securedot.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.ml.ModelState
import com.metawiz.securedot.ui.components.ActionTile
import com.metawiz.securedot.ui.components.MascotBadge
import com.metawiz.securedot.ui.components.PrivacyPill
import com.metawiz.securedot.ui.strings.LocalizedStrings
import com.metawiz.securedot.ui.theme.SignalColors

@Composable
fun HomeScreen(
    options: Options,
    modelState: ModelState,
    asrReady: Boolean,
    ready: Boolean,
    onManageProtection: () -> Unit,
    onToggleLive: (Boolean) -> Unit,
    onOpenScan: () -> Unit,
    onOpenAudioScan: () -> Unit,
    onCycleLanguage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val copy = LocalizedStrings.forLang(options.lang)
    val active = options.live && ready
    val heroAccent = if (active) SignalColors.SafeEmerald else SignalColors.AnalyzingAmber
    val heroContainer = when {
        active && options.dark -> SignalColors.SafeContainerDark
        active -> SignalColors.SafeContainerLight
        options.dark -> SignalColors.AnalyzingContainerDark
        else -> SignalColors.AnalyzingContainerLight
    }
    val heroTextColor = when {
        active && options.dark -> SignalColors.SafeTextDark
        active -> SignalColors.SafeTextLight
        options.dark -> SignalColors.AnalyzingTextDark
        else -> SignalColors.AnalyzingTextLight
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        // Top header with mascot badge & settings button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                MascotBadge(size = 52.dp, borderColor = heroAccent)
                Column {
                    Text(
                        text = "SecureDot",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = copy.appTagline,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FilledTonalIconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = copy.settingsTitle,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        // Hero status card with Live Protection toggle
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = heroContainer,
            border = BorderStroke(2.dp, heroAccent),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = if (active) Icons.Rounded.Shield else Icons.Rounded.PauseCircle,
                        contentDescription = null,
                        tint = heroAccent,
                        modifier = Modifier.size(42.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (active) copy.protectedTitle else copy.pausedTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = heroTextColor,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (!active) copy.pausedSubtitle
                            else if (options.mode == com.metawiz.securedot.data.Protection.NOTIFICATIONS)
                                when (options.lang) {
                                    "mr" -> "नवीन मेसेज सूचना तपासल्या जात आहेत."
                                    "hi" -> "नई संदेश सूचनाओं की जाँच चालू है।"
                                    else -> "Checking new message notifications."
                                }
                            else copy.protectedSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = heroTextColor,
                        )
                    }
                }
                HorizontalDivider(color = heroAccent.copy(alpha = 0.25f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${copy.liveProtection}: ${if (active) copy.liveOn else copy.liveOff}",
                        style = MaterialTheme.typography.titleMedium,
                        color = heroTextColor,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = active,
                        onCheckedChange = onToggleLive,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SignalColors.SafeEmerald,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = SignalColors.AnalyzingAmber,
                        ),
                    )
                }
            }
        }

        // 2×2 Action Grid
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ActionTile(
                    title = copy.liveProtection,
                    subtitle = when (options.lang) {
                        "mr" -> "सेटिंग्ज"
                        "hi" -> "सेटिंग्स"
                        else -> "Manage access"
                    },
                    icon = if (active) Icons.Rounded.Security else Icons.Rounded.Pause,
                    accent = heroAccent,
                    onClick = onManageProtection,
                    modifier = Modifier.weight(1f),
                )
                ActionTile(
                    title = copy.scanQrOrLink,
                    subtitle = copy.scanQrOrLinkSub,
                    icon = Icons.Rounded.QrCodeScanner,
                    accent = SignalColors.SafeEmerald,
                    onClick = onOpenScan,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ActionTile(
                    title = copy.checkCallAudio,
                    subtitle = copy.checkCallAudioSub,
                    icon = Icons.Rounded.GraphicEq,
                    accent = SignalColors.AnalyzingAmber,
                    onClick = onOpenAudioScan,
                    modifier = Modifier.weight(1f),
                )
                ActionTile(
                    title = "${copy.languageTile}: ${LocalizedStrings.languageDisplayName(options.lang)}",
                    subtitle = "मराठी · HI · EN",
                    icon = Icons.Rounded.Translate,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = onCycleLanguage,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // DPDP-ready privacy pill
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            PrivacyPill(text = copy.privacyPill, onClick = onOpenPrivacy)
        }

        // Anonymized device summary card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = copy.alertsSummaryTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SummaryStatBox(
                        label = copy.scansLabel,
                        value = options.totalScans.toString(),
                        accent = SignalColors.SafeEmerald,
                        modifier = Modifier.weight(1f),
                    )
                    SummaryStatBox(
                        label = copy.threatsLabel,
                        value = options.count.toString(),
                        accent = if (options.count > 0) SignalColors.ThreatCrimson else SignalColors.SafeEmerald,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (options.categoryCounts.isEmpty()) {
                    Text(
                        text = copy.noThreatsYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    options.categoryCounts.entries.sortedByDescending { it.value }.take(4).forEach { (type, count) ->
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = LocalizedStrings.scamLabel(type, options.lang),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SignalColors.ThreatCrimson,
                            )
                        }
                    }
                }
            }
        }

        // On-device ML & Phase 6 note
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(14.dp),
            ) {
                Text(
                    text = "${copy.modelStatusTitle}: TFLite = ${modelState.name} · ASR = ${if (asrReady) "READY" else "Unavailable"}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = copy.phaseNote,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SummaryStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
