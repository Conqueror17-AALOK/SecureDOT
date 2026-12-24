package com.metawiz.securedot.service

import android.Manifest
import android.app.*
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.metawiz.securedot.*
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.Protection
import com.metawiz.securedot.ui.strings.LocalizedStrings
import kotlinx.coroutines.*

/** Incoming alerts only. No notification history, sender fields, actions or remote inputs. */
class NotificationFallbackService : NotificationListenerService() {
    private val app get() = application as SecureDotApp
    private val scanner by lazy { LiveScanner(app) }
    private val recent = RecentChecks(SystemClock::elapsedRealtime)
    private val manager get() = requireNotNull(getSystemService(NotificationManager::class.java))
    private var scope: CoroutineScope? = null
    private var options: Options? = null
    private var expiry: Job? = null
    private val signal get() = app.notificationSignal
    private val jobs = mutableMapOf<String, Job>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        disconnect()
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, "SecureDot scam warnings", NotificationManager.IMPORTANCE_HIGH
        ).apply { lockscreenVisibility = Notification.VISIBILITY_SECRET })
        val active = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = active
        active.launch {
            app.preferences.options.collect { opts ->
                val next = opts.takeIf { it.live && it.mode == Protection.NOTIFICATIONS }
                if (options != next) reset()
                options = next
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val opts = options ?: return
        val pkg = sbn?.packageName ?: return
        if (pkg !in LivePolicy.notifications || sbn.isOngoing ||
            getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        if (!manager.areNotificationsEnabled()) return
        val notice = sbn.notification
        if (notice.category in setOf(Notification.CATEGORY_CALL, Notification.CATEGORY_SERVICE) ||
            notice.flags and Notification.FLAG_GROUP_SUMMARY != 0 ||
            notice.visibility == Notification.VISIBILITY_SECRET) return
        val text = runCatching {
            (notice.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: notice.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim()
        }.getOrNull() ?: return
        if (text.length !in 3..4096 || LivePolicy.sensitiveText(text)) return
        val key = recent.key(pkg, text)
        if (recent.get(key) != null || jobs.containsKey(key) || jobs.size >= 8) return
        val active = scope ?: return
        val batch = mutableListOf(Visible(text, Unit))
        jobs[key] = active.launch {
            try {
                signal.busy(key, true)
                delay(250)
                if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return@launch
                var shown = false
                scanner.scan(pkg, batch, opts) { warning, busy ->
                    if (opts == options) signal.busy(key, busy)
                    if (warning != null && !shown && opts == options) {
                        shown = true
                        postWarning(warning.hit, opts.lang)
                    }
                }
                recent.put(key, null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A revoked permission or malformed notification must never be logged.
            } finally {
                signal.busy(key, false)
                batch.clear()
                jobs.remove(key)
            }
        }
    }

    private fun postWarning(hit: Hit, lang: String) {
        if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val copy = LocalizedStrings.forLang(lang)
        manager.notify(ID, Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_alert)
            .setContentTitle(copy.threatTitle)
            .setContentText(LocalizedStrings.scamLabel(hit.type, lang) + " · " + hit.score + "/100")
            .setContentIntent(open).setAutoCancel(true).setTimeoutAfter(90_000)
            .setVisibility(Notification.VISIBILITY_SECRET).setLocalOnly(true).build())
        signal.warning(true)
        expiry?.cancel()
        expiry = scope?.launch {
            delay(90_000)
            signal.warning(false)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?, reason: Int) {
        // Opening the warning auto-cancels it. Keep the red state on the dashboard
        // for the remaining alert lifetime instead of immediately showing green.
        if (sbn?.packageName == packageName && sbn.id == ID && reason != REASON_CLICK) {
            expiry?.cancel()
            signal.warning(false)
        }
    }

    private fun reset() {
        expiry?.cancel()
        signal.clear()
        jobs.values.toList().forEach { it.cancel() }
        jobs.clear()
        scanner.clear()
        recent.clear()
        manager.cancel(ID)
    }

    private fun disconnect() {
        options = null
        scope?.cancel()
        scope = null
        reset()
    }

    override fun onListenerDisconnected() {
        disconnect()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "securedot_warnings"
        private const val ID = 1930
    }
}
