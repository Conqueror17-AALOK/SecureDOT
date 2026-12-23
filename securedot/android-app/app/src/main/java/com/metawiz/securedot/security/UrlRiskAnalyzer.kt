package com.metawiz.securedot.security

import java.net.IDN
import java.text.Normalizer

data class UrlFinding(val url: String, val host: String?, val allowlisted: Boolean,
                      val bankDistance: Int?, val flags: Set<String>)

class UrlRiskAnalyzer(private val rules: Rules) {
    companion object {
        val links = Regex("""(?i)(?<![\p{L}\d_@.-])(?:https?://[^\s<>"']+|(?:(?:[\p{L}\p{M}\d_-]{1,63}[.。．])+(?:[\p{L}]{2,63}|xn--[\w-]+)|(?:\d{1,3}\.){3}\d{1,3})(?![\w-])(?::\d+)?(?:[/?#][^\s<>"']*)?)""")
        private val kyc = Regex("""(?i)\b(e[- ]?)?kyc\b|केवाईसी|केवायसी""")
        private val aliases = "10аеіоѕсхрιοıв".toList().zip("ioaeioscxpioib".toList()).toMap()
        private fun distance(a: String, b: String): Int {
            var row = IntArray(b.length + 1) { it }
            a.forEachIndexed { i, c ->
                val next = IntArray(b.length + 1)
                next[0] = i + 1
                b.forEachIndexed { j, d ->
                    next[j+1] = minOf(row[j+1]+1, next[j]+1, row[j] + if (c == d) 0 else 1)
                }
                row = next
            }
            return row.last()
        }
    }

    fun check(text: String): List<UrlFinding> {
        val hasKyc = kyc.containsMatchIn(text)
        return links.findAll(text).map {
            val raw = it.value.trimEnd { c -> c in ".,;:!?)}।" }
            val url = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw else "https://$raw"
            val authority = url.substringAfter("://").takeWhile { c -> c !in "/?#" }
            val address = authority.substringAfterLast('@')
            val ipv6 = address.startsWith("[") && ']' in address
            val host = runCatching {
                if (ipv6) address.substringAfter('[').substringBefore(']')
                else IDN.toASCII(address.substringBefore(':')).lowercase().trimEnd('.')
            }.getOrNull()
            if (host.isNullOrEmpty() || host.length > 253)
                return@map UrlFinding(url, null, false, null, setOf("invalid_host"))
            fun matches(domains: Collection<String>) = domains.any { d -> host == d || host.endsWith(".$d") }
            val allowed = matches(rules.allowed)
            val flags = mutableSetOf<String>()
            if ('@' in authority) flags += "userinfo"
            if (ipv6 || host.split('.').let { parts -> parts.size == 4 && parts.all { part -> part.toIntOrNull() in 0..255 } })
                flags += "ip_literal"
            if (matches(rules.shorteners)) flags += "shortener"
            if (host.substringAfterLast('.') in rules.tlds) flags += "suspicious_tld"
            val skeleton = Normalizer.normalize(IDN.toUnicode(host).lowercase(), Normalizer.Form.NFKD)
                .replace(Regex("""\p{M}"""), "").map { ch -> aliases[ch] ?: ch }.joinToString("").removePrefix("www.")
            val edits = rules.banks.minOf { bank -> distance(skeleton, bank) }
            if (!allowed) {
                val tokens = skeleton.split('.', '-')
                val imitation = rules.banks.any { bank ->
                    val brand = bank.substringBefore('.')
                    brand in tokens || bank in skeleton ||
                        tokens.dropLast(1).any { token ->
                            (brand.length >= 4 || skeleton.endsWith(".bank.in")) && distance(token, brand) <= 1
                        } || tokens.any { token ->
                            listOf("kyc","bank","login","verify","update").any { suffix -> token.startsWith(brand + suffix) }
                        }
                }
                if (edits <= 1 || imitation) flags += "bank_lookalike"
                if (hasKyc) flags += "kyc_link"
            }
            UrlFinding(url, host, allowed, edits, flags)
        }.toList()
    }
}
