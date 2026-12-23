package com.metawiz.securedot.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.Protection
import com.metawiz.securedot.ml.ModelState
import com.metawiz.securedot.ui.components.ActionTile
import com.metawiz.securedot.ui.components.DotState
import com.metawiz.securedot.ui.components.SecureDot
import com.metawiz.securedot.ui.strings.LocalizedStrings
import com.metawiz.securedot.ui.strings.UiCopy
import com.metawiz.securedot.ui.theme.SignalColors

@Composable
fun HomeScreen(
    options: Options,
    modelState: ModelState,
    asrReady: Boolean,
    ready: Boolean,
    notificationState: DotState,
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
    val notifications = options.mode == Protection.NOTIFICATIONS
    val state = if (active && notifications) notificationState else DotState.IDLE
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val green = if (options.dark) SignalColors.SafeTextDark else Color(0xFF008459)
    val topColor = when (state) {
        DotState.DANGER -> colors.errorContainer
        DotState.ANALYZING, DotState.CAUTION -> if (options.dark)
            SignalColors.AnalyzingContainerDark else SignalColors.AnalyzingContainerLight
        DotState.IDLE -> if (options.dark) Color(0xFF10382F) else Color(0xFFD4F9E8)
    }
    var guide by remember { mutableStateOf(false) }
    if (guide) DotGuide(copy) { guide = false }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .background(Brush.verticalGradient(listOf(topColor, colors.background),
                endY = with(LocalDensity.current) { 414.dp.toPx() }))
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(buildAnnotatedString {
                append("Secure")
                withStyle(SpanStyle(color = green)) { append("DOT") }
            }, modifier = Modifier.weight(1f), style = type.headlineLarge,
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
            Surface(onClick = onOpenSettings, shape = CircleShape,
                shadowElevation = 3.dp, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Settings, copy.settingsTitle, Modifier.padding(11.dp))
            }
        }
        Box(Modifier.clickable(role = Role.Button, onClickLabel = copy.dotGuide) { guide = true }
            .semantics(mergeDescendants = true) { }, contentAlignment = Alignment.Center) {
            SecureDot(state, Modifier.fillMaxWidth().height(206.dp), hero = true)
            Icon(Icons.Rounded.Info, copy.dotGuide, Modifier.align(Alignment.BottomEnd)
                .padding(9.dp).size(20.dp), tint = colors.onSurfaceVariant.copy(alpha = .72f))
        }

        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(when {
                !active -> copy.pausedTitle
                state == DotState.DANGER -> copy.threatTitle
                state == DotState.ANALYZING -> copy.analyzingTitle
                else -> copy.protectedTitle
            }, style = type.headlineLarge, fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center, letterSpacing = (-.6).sp)
            Text(when {
                !active -> copy.pausedSubtitle
                state == DotState.DANGER -> copy.notificationWarning
                notifications -> when (options.lang) {
                    "mr" -> "नवीन मेसेज सूचना तपासल्या जात आहेत."
                    "hi" -> "नई संदेश सूचनाओं की जाँच चालू है।"
                    else -> "Checking new message notifications."
                }
                else -> copy.protectedSubtitle
            }, style = type.bodyMedium, textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
        }

        Spacer(Modifier.height(18.dp))
        Surface(shape = RoundedCornerShape(18.dp), shadowElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp)
                .toggleable(active, role = Role.Switch, onValueChange = onToggleLive)
                .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(if (active) Icons.Rounded.VerifiedUser else Icons.Rounded.PauseCircle,
                    null, Modifier.size(29.dp), tint = if (active) green else colors.onSurfaceVariant)
                Text(copy.liveProtection, Modifier.weight(1f).padding(horizontal = 12.dp),
                    style = type.titleMedium)
                Switch(checked = active, onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF009867),
                        checkedThumbColor = Color.White))
            }
        }

        SectionTitle(copy.quickActions)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            ActionTile(copy.liveProtection, when (options.lang) {
                "mr" -> "सेटिंग्ज"
                "hi" -> "सेटिंग्स"
                else -> "Manage access"
            }, Icons.Rounded.VerifiedUser, green, onManageProtection, Modifier.weight(1f))
            ActionTile(copy.scanQrOrLink, copy.scanQrOrLinkSub, Icons.Rounded.QrCodeScanner,
                if (options.dark) Color(0xFFFFCB61) else Color(0xFFAE7000), onOpenScan, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            ActionTile(copy.checkCallAudio, copy.checkCallAudioSub, Icons.Rounded.PhoneInTalk,
                if (options.dark) Color(0xFFC4ADFF) else Color(0xFF7446D5), onOpenAudioScan, Modifier.weight(1f))
            ActionTile(copy.languageTile, LocalizedStrings.languageDisplayName(options.lang),
                Icons.Rounded.Translate, if (options.dark) Color(0xFF82CCFF) else Color(0xFF0878BD),
                onCycleLanguage, Modifier.weight(1f))
        }

        SectionTitle(copy.alertsSummaryTitle)
        Surface(shape = RoundedCornerShape(20.dp), shadowElevation = 3.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                val danger = colors.onErrorContainer
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Stat(options.totalScans, copy.scansLabel, green)
                    VerticalDivider(Modifier.height(38.dp))
                    Stat(options.count, copy.threatsLabel, if (options.count > 0) danger else green)
                }
                options.categoryCounts.entries.sortedByDescending { it.value }.take(4).forEach { (key, n) ->
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Row {
                        Text(LocalizedStrings.scamLabel(key, options.lang),
                            Modifier.weight(1f), style = type.bodyMedium)
                        Text(n.toString(), style = type.labelLarge, color = danger)
                    }
                }
            }
        }
        TextButton(onClick = onOpenPrivacy, modifier = Modifier.padding(vertical = 6.dp)) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(18.dp), tint = green)
            Spacer(Modifier.width(8.dp))
            Text(copy.privacyPill, color = green, style = type.labelMedium)
        }
        Text("${copy.modelStatusTitle} · TFLite ${modelState.name} · ASR ${if (asrReady) "READY" else "Unavailable"}",
            style = type.labelMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(top = 19.dp, bottom = 10.dp),
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
}

@Composable
private fun RowScope.Stat(value: Int, label: String, accent: Color) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.headlineMedium, color = accent)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DotGuide(copy: UiCopy, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(copy.dotGuide, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                for ((state, label) in listOf(DotState.IDLE to copy.safeTitle,
                    DotState.ANALYZING to copy.analyzingTitle, DotState.DANGER to copy.threatTitle)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SecureDot(state, Modifier.size(78.dp))
                        Text(label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) {
            Text(androidx.compose.ui.res.stringResource(android.R.string.ok),
                color = MaterialTheme.colorScheme.onPrimaryContainer)
        } },
    )
}
