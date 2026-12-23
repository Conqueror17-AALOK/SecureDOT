package com.metawiz.securedot.service

import com.metawiz.securedot.security.*
import java.security.MessageDigest
import java.security.SecureRandom

object LivePolicy {
    const val CHROME = "com.android.chrome"
    val notifications = setOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging")
    val screens = notifications + setOf("org.telegram.messenger", CHROME)

    private val blockedId = Regex(
        """(?i)password|passcode|passwd|credential|pin_?(entry|input|field|pad|view)|upi_?pin|otp_?(input|field)|incognito|photo_?picker|media_?viewer|gallery|autofill|card_?number|cvv"""
    )
    private val sensitive = Regex(
        """(?i)\b(upi[ -]?pin|enter (your )?(pin|password|passcode|otp)|password manager|net ?banking|internet banking|mobile banking|incognito|bank login|card number|cvv)\b|यूपी[आईआय]+ पिन|पिन (डालें|टाका)|पासवर्ड"""
    )
    fun blocked(id: String, password: Boolean) = password || blockedId.containsMatchIn(id)
    fun sensitiveText(text: String) = sensitive.containsMatchIn(text)
    private val pay = Regex("""(?i)upi://pay/?\?\S+""")
    private val signals = mapOf(
        "identity request" to Regex("""(?i)\bkyc\b|केवाईसी|केवायसी"""),
        "arrest threat" to Regex("""(?i)\barrest\b|police|cbi\b|अटक|गिरफ्तार"""),
        "earnings offer" to Regex("""(?i)deposit|guaranteed|investment|earn money|trading|मुनाफा|गुंतवणूक|नफा"""),
        "support request" to Regex("""(?i)helpline|customer[ -]?(care|service)|support|हेल्पलाइन"""),
        "payment request" to Regex("""(?i)\bupi\b|refund|cashback|scan.{0,20}receive|रिफंड|पैसे मिळ"""),
        "account warning" to Regex("""(?i)\botp\b|urgent|account.{0,20}(blocked|suspended)|ओटीपी""")
    )

    /** Never construct server text from arbitrary message substrings. */
    fun signals(text: String, analysis: Analysis): Set<String> = buildSet {
        addAll(signals.filterValues { it.containsMatchIn(text) }.keys)
        if (analysis.urls.isNotEmpty()) add("link present")
        if (analysis.flags.isNotEmpty()) add("local risk indicators")
    }

    fun analyze(engine: SecurityEngine, text: String): Analysis {
        val caption = pay.replace(text, " ")
        return pay.findAll(text).map { engine.analyze(caption, it.value) }
            .maxByOrNull { it.score } ?: engine.analyze(caption)
    }

    fun summarize(analysis: Analysis, tags: Set<String>, channel: String, lang: String): Map<String, Any?> {
        val labels = tags.intersect(signals.keys + setOf("link present", "local risk indicators"))
        return mapOf(
            "request_id" to java.util.UUID.randomUUID().toString(),
            "channel" to channel.takeIf { it in setOf("url","sms","whatsapp","qr") }.orEmpty().ifEmpty { "text" },
            "preferred_language" to (lang.takeIf { it in setOf("mr","hi") } ?: "en"),
            "scrubbed_text" to labels.sorted().joinToString(", "),
            "urls" to emptyList<String>(), "upi_payload" to null,
            "helpline_flags" to analysis.flags.filter { it == "unverified_helpline" },
            "local_risk_score" to analysis.score.coerceIn(0, 100)
        )
    }
}

data class Hit(val type: String, val score: Int, val flags: Set<String>)

/** Keys are salted per service lifetime. Values contain only classifications or a negative result. */
class RecentChecks(private val now: () -> Long) {
    private val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
    data class Entry(val at: Long, val hit: Hit?)
    private val entries = LinkedHashMap<String, Entry>(128, 0.75f, true)

    fun key(pkg: String, text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pkg.toByteArray())
        digest.update(0.toByte())
        return java.math.BigInteger(1, digest.digest(text.toByteArray())).toString(16)
    }

    fun get(key: String): Entry? {
        val elapsed = now()
        entries.entries.removeAll { elapsed - it.value.at >= 30_000 }
        return entries[key]
    }

    fun put(key: String, hit: Hit?) {
        entries[key] = Entry(now(), hit)
        if (entries.size > 128) entries.remove(entries.keys.first())
    }

    fun clear() = entries.clear()
}

/** Coordinates are physical screen pixels, relative to the usable screen origin. */
fun anchorY(top: Int, bottom: Int, height: Int, viewport: Int, gap: Int): Int {
    val last = (viewport - height).coerceAtLeast(0)
    val below = bottom + gap
    return (if (below <= last) below else top - gap - height).coerceIn(0, last)
}
