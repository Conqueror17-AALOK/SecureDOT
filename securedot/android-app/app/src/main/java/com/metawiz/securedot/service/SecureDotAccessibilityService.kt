package com.metawiz.securedot.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.content.res.Configuration
import android.graphics.Rect
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.metawiz.securedot.SecureDotApp
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.Protection
import com.metawiz.securedot.security.UrlRiskAnalyzer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine

class SecureDotAccessibilityService : AccessibilityService() {
    private val app get() = application as SecureDotApp
    private val scanner by lazy { LiveScanner(app) }
    private val overlay by lazy { OverlayController(this, app.voicePlayer) }
    private var scope: CoroutineScope? = null
    // Only screen mode can populate current or request a screen snapshot.
    private var current: Options? = null
    private var live: Options? = null
    private var receiverRegistered = false
    private val displayReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF || !unlocked()) {
                clearWindow()
                overlay.hide()
            } else {
                refreshMascot()
                if (current != null) schedule()
            }
        }
    }

    private fun unlocked() =
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false &&
            getSystemService(PowerManager::class.java)?.isInteractive == true

    private fun refreshMascot() {
        val options = live
        val state = floatingState(options, unlocked(), app.notificationSignal.state.value, app.manualSignal.value)
        if (state != null && options != null) {
            overlay.show(options.lang, options.dark, options.mode, state, options.largeText)
        } else if (foreground == null || !unlocked()) {
            overlay.hide()
        }
    }
    private var debounce: Job? = null
    private var work: Job? = null
    private var foreground: Pair<String, Int>? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        stopMonitoring()
        val jobs = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = jobs
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, displayReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
        jobs.launch {
            combine(app.preferences.options, app.notificationSignal.state, app.manualSignal) {
                options, _, _ -> options.takeIf { it.live && it.mode != Protection.OFF }
            }.collect { options ->
                if (live != options) {
                    live = options
                    current = options?.takeIf { it.mode == Protection.SCREEN }
                    clearWindow()
                    if (current != null) schedule()
                }
                refreshMascot()
            }
        }
        // With a package filter Android does not send events for the app we switch to.
        // Check identity only during a scan session, never for the idle mascot.
        jobs.launch {
            while (isActive) {
                delay(180)
                val active = foreground ?: continue
                if (identity() != active) clearWindow()
            }
        }
    }

    private fun identity(): Pair<String, Int>? = runCatching {
        if (current == null || !unlocked()) return null
        val root = rootInActiveWindow ?: return null
        try {
            val pkg = root.packageName?.toString() ?: return null
            if (pkg !in LivePolicy.screens || root.isPassword) return null
            pkg to root.windowId
        } finally { release(root) }
    }.getOrNull()

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (current == null || event == null) return
        val pkg = event.packageName?.toString()
        if (pkg !in LivePolicy.screens || event.isPassword ||
            LivePolicy.blocked(event.className?.toString().orEmpty(), false)) {
            clearWindow()
            return
        }
        val previous = foreground
        if (previous != null && (previous.first != pkg || previous.second != event.windowId)) clearWindow()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            overlay.clearScreen()
        } else if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) overlay.hideCard()
        schedule()
    }

    private fun schedule() {
        debounce?.cancel()
        work?.cancel()
        debounce = scope?.launch {
            delay(220)
            val options = current ?: return@launch
            val active = identity() ?: return@launch clearWindow()
            foreground = active
            val nodes = try {
                withContext(Dispatchers.IO) { snapshot(active) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) { null }
            if (nodes == null || identity() != active) return@launch clearWindow()
            overlay.show(options.lang, options.dark, options.mode, app.manualSignal.value, options.largeText)
            if (nodes.isNotEmpty()) overlay.startCheck()
            work = launch {
                try {
                    scanner.scan(active.first, nodes, options) { warning, busy ->
                        if (active == foreground && active == identity()) overlay.render(warning, busy)
                        else clearWindow()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    clearWindow()
                }
            }
        }
    }

    /** Reject the whole snapshot on sensitive UI. Never read editable fields, except
     * Chrome's unfocused address bar. No screenshots, descriptions or event text. */
    private suspend fun snapshot(active: Pair<String, Int>): MutableList<Visible<Rect>>? {
        val root = rootInActiveWindow ?: return null
        val captured = mutableListOf<Visible<Rect>>()
        val context = currentCoroutineContext()
        var visited = 0
        var length = 0
        fun walk(node: AccessibilityNodeInfo, depth: Int): Boolean {
            context.ensureActive()
            if (++visited > 600 || depth > 40) return false
            if (node.windowId != active.second || node.packageName?.toString() != active.first) return false
            if (!node.isVisibleToUser) return true
            val id = node.viewIdResourceName.orEmpty()
            if (LivePolicy.blocked(id, node.isPassword)) return false
            val address = active.first == LivePolicy.CHROME && id == "com.android.chrome:id/url_bar"
            if (address && node.isFocused) return false
            if (address || (!node.isEditable && node.className?.toString() != "android.widget.EditText")) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (!bounds.isEmpty) {
                    val value = node.text?.toString()?.trim().orEmpty()
                    if (LivePolicy.sensitiveText(value)) return false
                    if (address && UrlRiskAnalyzer(app.rules).check(value).any { link ->
                        app.rules.banks.any { link.host == it || link.host?.endsWith(".$it") == true }
                    }) return false
                    if (value.length > 4096 || length + value.length > 32768) return false
                    if (value.length >= 3) {
                        length += value.length
                        val item = Visible(value, bounds)
                        if (address) captured.add(0, item) else captured.add(item)
                    }
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                try {
                    if (!walk(child, depth + 1)) return false
                } finally { release(child) }
            }
            return true
        }
        return try { if (walk(root, 0)) captured else null } finally { release(root) }
    }

    @Suppress("DEPRECATION")
    private fun release(node: AccessibilityNodeInfo) {
        if (android.os.Build.VERSION.SDK_INT < 33) node.recycle()
    }

    private fun clearWindow() {
        debounce?.cancel()
        work?.cancel()
        foreground = null
        scanner.clear()
        overlay.clearScreen()
        if (live?.pinMascot != true || !unlocked()) overlay.hide()
    }

    private fun stopMonitoring() {
        if (receiverRegistered) {
            unregisterReceiver(displayReceiver)
            receiverRegistered = false
        }
        live = null
        current = null
        scope?.cancel()
        scope = null
        clearWindow()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clearWindow()
        overlay.hide()
        refreshMascot()
        if (current != null) schedule()
    }

    override fun onInterrupt() = clearWindow()
    override fun onUnbind(intent: Intent?): Boolean {
        stopMonitoring()
        return super.onUnbind(intent)
    }
    override fun onDestroy() {
        stopMonitoring()
        super.onDestroy()
    }
}
