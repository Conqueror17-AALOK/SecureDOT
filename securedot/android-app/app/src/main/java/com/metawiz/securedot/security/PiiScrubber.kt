package com.metawiz.securedot.security

object PiiScrubber {
    private val cue = """(?:OTP|one[- ]time (?:password|passcode)|verification code|ओटीपी)"""
    private val pin = """(?:UPI[ -]?PIN|यूपीआई पिन|यूपीआय पिन)"""
    private val sep = """(?:\s*(?:is|of|equals|है|आहे))?[\s:=#./-]*"""
    private val stop = """(?!(?i:kyc|otp|upi|urgent|immediately|now|please|click|verify|update|your|call|account|bank|support|customer|refund|pay|scan|pan|aadhaar|card|balance|phone|mobile|from|is|has|do|sbi|hdfc)\b)"""
    private val name = """[\p{L}\p{M}][\p{L}\p{M}'-]*"""
    private fun segment(value: String): String {
        var s = value
        fun replace(pattern: String, replacement: String) {
            s = Regex(pattern).replace(s, replacement)
        }
        for ((tag, label, limit) in listOf(Triple("UPI_PIN", pin, 5), Triple("OTP", cue, 7))) {
            val digits = """(?<!\d)\d(?:[ -]?\d){3,$limit}(?!\d)"""
            replace("""(?i)(\b$label\b$sep)$digits""", "$1[$tag]")
            replace("""(?i)$digits(?=\s+(?:(?:is|as)\s+)?(?:your\s+)?$label\b)""", "[$tag]")
            replace("""(?i)(\b$label\b[^,;.!?\n\d]{1,48}?\bis\s+)$digits""", "$1[$tag]")
        }
        replace("""(?i)(\b(?:(?:avl|avail(?:able)?|current|closing|net)\.?\s*)?bal(?:ance)?\.?$sep)(?:(?:INR|Rs\.?|₹)\s*)?\d[\d,]*(?:\.\d{1,2})?""", "$1[BALANCE]")
        replace("""(?i)(\b(?:a/?c|acct|account)(?:\s*(?:no\.?|number|#))?\b$sep)(?:[X*]+\s*)?\d(?:[ -]?\d){3,19}(?!\d)""", "$1[ACCOUNT_NO]")
        replace("""(?i)(\bcard(?:\s*(?:no\.?|number|ending(?: in)?))?$sep)(?:[X*]+\s*)?\d(?:[ -]?\d){3,18}(?!\d)""", "$1[CARD]")
        replace("""(?<!\d)\d{4}(?:[ -]\d{4}){3}(?!\d)""", "[CARD]")
        replace("""(?<!\d)\d{4}(?:[ -]\d{4}){2}(?!\d)""", "[AADHAAR]")
        replace("""(?i)(\baadha+a?r(?:\s*(?:no\.?|number))?[\s:#=-]*)\d{12}\b""", "$1[AADHAAR]")
        replace("""(?<!\d)(?:(?:\+?91|0)[ -]?)?[6-9](?:[ -]?\d){9}(?!\d)""", "[PHONE]")
        s = Regex("""(?<!\d)\d(?:[ -]?\d){8,18}(?!\d)""").replace(s) {
            when (it.value.count(Char::isDigit)) {
                12 -> "[AADHAAR]"
                in 13..19 -> "[CARD]"
                else -> "[ACCOUNT_NO]"
            }
        }
        replace("""(?i)\b[A-Z]{5}\d{4}[A-Z]\b""", "[PAN]")
        replace("""^$stop[A-Z][a-z]+(?: [A-Z][a-z]+)?(?=,\s+(?i:your|you|please)\b)""", "[NAME]")
        replace("""((?i:\b(?:(?:dear|hello|hi|mr\.?|mrs\.?|ms\.?|my name is)\s+|name\s*[:=]|account holder\s*[:=])\s*))$stop$name(?:[ \t]+$stop[A-Z][a-zA-Z'-]*){0,2}""", "$1[NAME]")
        return s
    }

    fun scrub(text: String): String = buildString {
        var start = 0
        UrlRiskAnalyzer.links.findAll(text).forEach { match ->
            append(segment(text.substring(start, match.range.first)))
            val base = Regex("""(?i)^(?:https?://)?[^/?#]+""").find(match.value)!!.value
            append(base)
            append(Regex("""[^?&#]+""").replace(match.value.drop(base.length)) { segment(it.value) })
            start = match.range.last + 1
        }
        append(segment(text.substring(start)))
    }
}
