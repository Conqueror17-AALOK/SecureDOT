package com.metawiz.securedot.ui.screens

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.NotificationManager
import android.content.ComponentName
import androidx.core.app.NotificationManagerCompat
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.PreferencesStore
import com.metawiz.securedot.data.Protection
import com.metawiz.securedot.service.NotificationFallbackService
import com.metawiz.securedot.service.SecureDotAccessibilityService
import kotlinx.coroutines.launch

@Composable
fun protectionReady(mode: Protection): Boolean {
    val context = LocalContext.current
    var ready by remember(mode) { mutableStateOf(false) }
    LifecycleResumeEffect(mode) {
        ready = when (mode) {
            Protection.SCREEN -> context.getSystemService(AccessibilityManager::class.java)
                ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { it.resolveInfo.serviceInfo.name == SecureDotAccessibilityService::class.java.name &&
                    it.resolveInfo.serviceInfo.packageName == context.packageName } == true
            Protection.NOTIFICATIONS -> {
                val manager = context.getSystemService(NotificationManager::class.java)
                manager?.areNotificationsEnabled() == true &&
                    if (Build.VERSION.SDK_INT >= 27) {
                        manager.isNotificationListenerAccessGranted(ComponentName(context, NotificationFallbackService::class.java))
                    } else context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
            }
            Protection.OFF -> false
        }
        onPauseOrDispose { }
    }
    return ready
}

@Composable
fun ProtectionScreen(options: Options, preferences: PreferencesStore, done: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var share by remember { mutableStateOf(options.liveServer) }
    var notice by remember { mutableStateOf("") }
    val remote = options.base.isNotBlank() || options.config.isNotBlank()
    val ready = protectionReady(options.mode)
    fun settings(action: String) {
        try {
            context.startActivity(Intent(action))
        } catch (_: SecurityException) {
            notice = "Android has restricted this setting. Manual scans are available."
        } catch (_: android.content.ActivityNotFoundException) {
            notice = "Open Android Settings to manage this permission."
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) settings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        else notice = "Notifications are off. You can still check messages manually."
    }
    fun consent(mode: Protection) {
        scope.launch {
            preferences.consent(mode, remote && share)
            when (mode) {
                Protection.SCREEN -> settings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                Protection.NOTIFICATIONS -> {
                    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else settings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                }
                Protection.OFF -> done()
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Choose your protection", style = MaterialTheme.typography.headlineLarge)
        Text("Both choices are optional. Manual scans and Share work without these permissions.",
            style = MaterialTheme.typography.bodyLarge)
        if (options.mode != Protection.OFF) {
            Text(when {
                !options.live -> "Paused"
                !ready -> "Android permission still needed"
                options.mode == Protection.SCREEN -> "Screen checks enabled"
                else -> "Notification checks enabled"
            }, fontWeight = FontWeight.Bold)
        }
        Text("What stays private", style = MaterialTheme.typography.titleLarge)
        Text("Automatic checks keep text and positions in temporary memory. No screenshots, saved chats or automated taps. Banks, payment apps, PIN and password fields, password managers and galleries are excluded. SecureDot skips locked screens.")
        Text("Optional live server checks send only fixed risk labels, channel, language, a random request ID and score. No original text, phone numbers, URLs, OTPs or UPI IDs are included. Your server can see your IP address.")
        Text("Manual and shared scans have separate settings. If you configure a server, those scans can send masked text and website names.")
        if (remote) Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = share, onCheckedChange = { share = it })
            Text("Allow automatic checks to send these signals to my configured server.")
        }
        Text("Screen checks", style = MaterialTheme.typography.titleLarge)
        Text("Accessibility reads visible messages in WhatsApp, WhatsApp Business, Google Messages and Telegram, plus the Chrome address bar and page text. SecureDot shows a floating status dot and warnings beside risky text. No separate draw-over-apps permission is needed.")
        Button(onClick = { consent(Protection.SCREEN) }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
            Text("I agree · Open Accessibility settings")
        }
        Text("Notification checks instead", style = MaterialTheme.typography.titleLarge)
        Text("Android grants broad notification access. SecureDot checks only new WhatsApp, WhatsApp Business and Google Messages notifications while unlocked. Hidden previews can’t be checked. Allow SecureDot to post warnings too.")
        OutlinedButton(onClick = { consent(Protection.NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
            Text("I agree · Set up notifications", color = MaterialTheme.colorScheme.onSurface)
        }
        Text("Choosing one mode stops the other. Pause from Home or turn off automatic checks below. Remove system access separately in Android Settings.")
        if (notice.isNotEmpty()) Text(notice)
        if (options.mode != Protection.OFF) {
            Button(onClick = done, modifier = Modifier.fillMaxWidth()) { Text("Return to Home") }
        }
        TextButton(onClick = { consent(Protection.OFF) }, modifier = Modifier.fillMaxWidth()) {
            Text("Use manual scans only", color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
