package com.metawiz.securedot.security

import com.google.gson.JsonObject
import com.google.gson.JsonParser

class Rules(private val load: (String) -> String) {
    private fun json(name: String) = JsonParser.parseString(load("$name.json")).asJsonObject
    private val domains = json("allowlist-domains")
    private val contacts = json("verified-helplines")
    private fun JsonObject.strings(key: String) = getAsJsonArray(key).map { it.asString }
    val banks = domains.strings("banks").map { it.removePrefix("www.") }.toSet()
    val allowed = banks + domains.strings("everyday") +
        domains.getAsJsonObject("institutions").entrySet().flatMap { (_, v) -> v.asJsonArray.map { it.asString } }
    val shorteners = domains.strings("url_shorteners")
    val tlds = domains.strings("suspicious_tlds") + "tk"
    val verified = listOf("banks", "national").flatMap { key ->
        contacts.getAsJsonArray(key).map { it.asJsonObject }
            .filter { it["status"].asString == "verified" }
            .flatMap { if (it.has("shortcode")) listOf(it["shortcode"].asString)
                else it.strings("toll_free") + it.strings("shortcodes") }
    }.toSet()
    val actions = json("scam-taxonomy").getAsJsonArray("scam_types").associate {
        it.asJsonObject["scam_type"].asString to it.asJsonObject.strings("safe_actions")
    }
}

class HelplineChecker(private val rules: Rules) {
    private val mobile = Regex("""(?<!\d)(?:(?:\+?91|0)[ -]?)?([6-9](?:[ -]?\d){9})(?!\d)""")
    private val cue = Regex("""(?i)\b(support|customer[ -]*(care|service)|help[ -]*line|kyc)\b|कस्टमर केयर|हेल्पलाइन|केवायसी|केवाईसी""")
    fun check(text: String): List<String> {
        val plain = UrlRiskAnalyzer.links.replace(text, " ")
        return mobile.findAll(plain).filter {
            cue.containsMatchIn(plain.substring(maxOf(0, it.range.first - 60), minOf(plain.length, it.range.last + 61)))
        }.map { it.groupValues[1].filter(Char::isDigit) }.filterNot(rules.verified::contains).distinct().toList()
    }
}

data class Analysis(val type: String, val score: Int, val flags: Set<String>, val urls: List<String>)

class SecurityEngine(val rules: Rules) {
    private val analyzer = UrlRiskAnalyzer(rules)
    private val helplines = HelplineChecker(rules)
    private val floors = mapOf("pay_instead_of_receive" to 100, "bank_lookalike" to 95,
        "kyc_link" to 90, "ip_literal" to 85, "userinfo" to 85, "unverified_helpline" to 85,
        "suspicious_tld" to 60, "shortener" to 35, "invalid_host" to 45, "unverified_vpa" to 25,
        "invalid_upi" to 40, "duplicate_field" to 60, "invalid_amount" to 40, "invalid_currency" to 40,
        "arrest_threat" to 85, "earnings_promise" to 75)
    fun analyze(text: String, payload: String? = null, laterScore: Int = 0): Analysis {
        val links = analyzer.check(text)
        val flags = links.flatMap { it.flags }.toMutableSet()
        flags += UpiQrParser.parse(payload, text).flags
        if (helplines.check(text).isNotEmpty()) flags += "unverified_helpline"
        if (Regex("(?i)digital arrest|डिजिटल (अरेस्ट|अटक)").containsMatchIn(text)) flags += "arrest_threat"
        if (Regex("(?i)guaranteed (daily )?(profit|returns)|pay .* to unlock (earnings|tasks)").containsMatchIn(text))
            flags += "earnings_promise"
        val score = maxOf(laterScore, flags.maxOfOrNull { floors[it] ?: 0 } ?: 0).coerceIn(0, 100)
        val type = when {
            "pay_instead_of_receive" in flags -> "qr_pay_trap"
            "kyc_link" in flags -> "fake_kyc"
            "unverified_helpline" in flags -> "fake_customer_care"
            "arrest_threat" in flags -> "digital_arrest"
            "earnings_promise" in flags -> "investment_task"
            score >= 50 && "duplicate_field" in flags -> "qr_pay_trap"
            score >= 50 -> "phishing_url"
            else -> "legitimate"
        }
        return Analysis(type, score, flags, links.map { it.url }.distinct())
    }
}
