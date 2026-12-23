package com.metawiz.securedot.service

import android.os.SystemClock
import com.metawiz.securedot.SecureDotApp
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.Protection
import com.metawiz.securedot.security.*
import kotlinx.coroutines.*

data class Visible<T>(val value: String, val position: T)
data class Warning<T>(val key: String, val hit: Hit, val position: T)

/** Cache and rendering are confined to the caller's main scope. */
class LiveScanner(
    private val engine: SecurityEngine,
    private val predict: (String, String, Analysis, Boolean) -> String?,
    private val review: suspend (Analysis, Set<String>, String, Options) -> Hit?,
    now: () -> Long,
) {
    constructor(app: SecureDotApp) : this(app.engine,
        { channel, text, local, upi -> app.gatekeeper.predict(channel, text, local, upi)?.label },
        app.analyzer::liveVerdict, SystemClock::elapsedRealtime)

    private val cache = RecentChecks(now)
    fun clear() = cache.clear()

    private data class Review<T>(val key: String, val position: T, val local: Analysis,
                                 val signals: Set<String>)

    /** Consume and release node strings before awaiting remote work. */
    suspend fun <T> scan(pkg: String, nodes: MutableList<Visible<T>>, options: Options,
                         update: (Warning<T>?, Boolean) -> Unit): Warning<T>? {
        val allowed = when (options.mode) {
            Protection.OFF -> false
            Protection.SCREEN -> pkg in LivePolicy.screens
            Protection.NOTIFICATIONS -> pkg in LivePolicy.notifications
        }
        if (!allowed || !options.live) {
            nodes.clear()
            return null
        }
        val channel = when (pkg) {
            LivePolicy.CHROME -> "url"
            "com.google.android.apps.messaging" -> "sms"
            "com.whatsapp", "com.whatsapp.w4b" -> "whatsapp"
            else -> "text"
        }
        val pending = mutableListOf<Review<T>>()
        var best: Warning<T>? = null
        var analyzing = false
        fun consider(key: String, hit: Hit?, position: T) {
            if (hit != null && hit.score > (best?.hit?.score ?: 0)) {
                best = Warning(key, hit, position)
                update(best, false)
            }
        }
        val unique = mutableSetOf<String>()
        try {
            // Prioritize potential payment and URL traps before model work on ordinary chat.
            nodes.sortByDescending { it.value.contains("upi://", true) || '.' in it.value }
            while (nodes.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val (raw, pos) = nodes.removeAt(0)
                if (LivePolicy.sensitiveText(raw)) continue
                val key = cache.key(pkg, raw)
                if (!unique.add(key)) continue
                val cached = cache.get(key)
                if (cached != null) {
                    consider(key, cached.hit, pos)
                    continue
                }
                val (local, tags) = withContext(Dispatchers.Default) {
                    val a = LivePolicy.analyze(engine, raw)
                    a.copy(urls = emptyList()) to LivePolicy.signals(raw, a)
                }
                val hard = local.type != "legitimate"
                if (hard) {
                    val hit = Hit(local.type, local.score, local.flags)
                    cache.put(key, hit)
                    consider(key, hit, pos)
                } else {
                    if (tags.isNotEmpty() && best == null && !analyzing) {
                        analyzing = true
                        update(null, true)
                    }
                    val gate = withContext(Dispatchers.Default) {
                        predict(channel, PiiScrubber.scrub(raw), local, raw.contains("upi://", true))
                    }
                    if (tags.isEmpty() || (gate == "safe_ignore" && local.score == 0 && "link present" !in tags)) {
                        cache.put(key, null)
                        continue
                    }
                }
                pending.add(Review(key, pos, local, tags))
            }
        } finally { nodes.clear() }

        // Collapse equivalent signal requests e.g. dozens of links on a page.
        val responses = mutableMapOf<Pair<Analysis, Set<String>>, Hit?>()
        withTimeoutOrNull(3100) {
            for (item in pending.sortedByDescending { it.local.score }) {
                val id = item.local to item.signals
                if (id !in responses && responses.size < 4 && options.liveServer) {
                    responses[id] = review(item.local, item.signals, channel, options)
                }
                val remote = responses[id]
                val hit = if (item.local.type != "legitimate") {
                    Hit(item.local.type, maxOf(item.local.score, remote?.score ?: 0), item.local.flags)
                } else remote
                cache.put(item.key, hit)
                consider(item.key, hit, item.position)
            }
        }
        update(best, false)
        return best
    }
}
