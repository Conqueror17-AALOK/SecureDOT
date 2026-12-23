package com.metawiz.securedot.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class SecureDotAccessibilityService : AccessibilityService() {
    private val app get() = application as SecureDotApp
    private val scanner by lazy { LiveScanner(app) }
    private val overlay by lazy { OverlayController(this, app.voicePlayer) }
    private var scope: CoroutineScope? = null
    private var current: Options? = null
    private var debounce: Job? = null
    private var work: Job? = null
    private var foreground: Pair<String, Int>? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        stopMonitoring()
        val jobs = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = jobs
        jobs.launch {
            app.preferences.options.map {
                it.takeIf { o -> o.live && o.mode == Protection.SCREEN }
            }.distinctUntilChanged().collect {
                clearWindow()
                current = it
                if (it != null) schedule()
            }
        }
        // With a package filter Android does not send events for the app we switch to.
        // Check foreground identity only while showing or preparing an overlay.
        jobs.launch {
            while (isActive) {
                delay(180)
                val active = foreground ?: continue
                if (identity() != active) clearWindow()
            }
        }
    }

    private fun identity(): Pair<String, Int>? = runCatching {
        if (current == null || getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false ||
            getSystemService(PowerManager::class.java)?.isInteractive != true) return null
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
            overlay.hide()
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
            overlay.show(options.lang, options.dark)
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
        overlay.hide()
    }

    private fun stopMonitoring() {
        current = null
        scope?.cancel()
        scope = null
        clearWindow()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clearWindow()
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
