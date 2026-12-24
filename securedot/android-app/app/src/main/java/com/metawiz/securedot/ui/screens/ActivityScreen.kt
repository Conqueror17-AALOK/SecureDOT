package com.metawiz.securedot.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.ui.components.DotState
import com.metawiz.securedot.ui.components.SecureDot
import com.metawiz.securedot.ui.strings.Labels
import com.metawiz.securedot.ui.strings.LocalizedStrings
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Intro(done: () -> Unit) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(1f, tween(1450, easing = LinearEasing))
        done()
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.background)))
        .safeDrawingPadding(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        SecureDot(DotState.IDLE, Modifier.fillMaxWidth().height(232.dp).graphicsLayer {
            val arrival = FastOutSlowInEasing.transform((time.value * 3).coerceAtMost(1f))
            alpha = arrival
            translationY = (1 - arrival) * size.height * .45f
            scaleX = .65f + .35f * arrival
            scaleY = scaleX
        }, hero = true, glasses = ((time.value - .26f) * 3).coerceIn(0f, 1f))
        Box(Modifier.graphicsLayer {
            alpha = ((time.value - .55f) * 4).coerceIn(0f, 1f)
            translationY = (1 - alpha) * 18.dp.toPx()
        }) { Wordmark() }
    }
}

@Composable
fun Totals(options: Options, open: (() -> Unit)? = null) {
    val copy = LocalizedStrings.forLang(options.lang)
    val colors = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(copy.scansLabel to options.totalScans, copy.threatsLabel to options.count).forEachIndexed { i, (label, value) ->
                if (i == 1) VerticalDivider(Modifier.height(42.dp))
                val count = remember { Animatable(0f) }
                LaunchedEffect(value) { count.animateTo(value.toFloat(), tween(650)) }
                Row(Modifier.weight(1f).padding(horizontal = 8.dp)
                    .clearAndSetSemantics { contentDescription = "$label $value" },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(if (i == 0) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null,
                        Modifier.size(27.dp), tint = if (i == 0) colors.onPrimaryContainer else colors.error)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.widthIn(max = 112.dp)) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                        Text(count.value.toInt().toString(), style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
    }
    val shape = RoundedCornerShape(18.dp)
    if (open != null) Surface(onClick = open, shape = shape, shadowElevation = 2.dp, content = content)
    else Surface(shape = shape, shadowElevation = 2.dp, content = content)
}

@Composable
fun ActivityScreen(options: Options, openScan: () -> Unit) {
    val labels = Labels(options.lang)
    val copy = LocalizedStrings.forLang(options.lang)
    val colors = MaterialTheme.colorScheme
    val fmt = remember(options.lang) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale(options.lang, "IN"))
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(labels.activity, style = MaterialTheme.typography.headlineLarge)
        Totals(options)
        Text(labels.recent, style = MaterialTheme.typography.titleLarge)
        Surface(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (options.recentAlerts.isEmpty()) {
                    Text(labels.empty, Modifier.padding(top = 20.dp), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = openScan, modifier = Modifier.padding(vertical = 16.dp)) { Text(labels.scan) }
                }
                options.recentAlerts.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider()
                    val threat = item.scamType != "legitimate"
                    val tone = when {
                        threat -> colors.onErrorContainer
                        item.uncertain -> if (options.dark) androidx.compose.ui.graphics.Color(0xFFFFCC77)
                            else androidx.compose.ui.graphics.Color(0xFF935400)
                        else -> colors.onPrimaryContainer
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(when {
                            threat -> Icons.Rounded.Warning
                            item.uncertain -> Icons.Rounded.Info
                            else -> Icons.Rounded.CheckCircle
                        }, null, tint = tone)
                        Column(Modifier.weight(1f)) {
                            Text(if (item.uncertain && !threat) copy.cautionTitle else LocalizedStrings.scamLabel(item.scamType, options.lang),
                                style = MaterialTheme.typography.labelLarge)
                            Text(fmt.format(Date(item.timestampMs)), style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant)
                        }
                        Text("${item.riskScore}/100", Modifier.background(tone.copy(alpha = .09f), RoundedCornerShape(12.dp))
                            .padding(8.dp), color = tone, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Text(labels.historyInfo, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}
