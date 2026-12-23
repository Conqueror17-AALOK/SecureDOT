package com.metawiz.securedot.security

import java.net.URLDecoder

data class UpiQr(val isPay: Boolean, val fields: Map<String, String>, val flags: Set<String>) {
    val pa get() = fields["pa"]
    val pn get() = fields["pn"]
    val am get() = fields["am"]
    val cu get() = fields["cu"]
    val mc get() = fields["mc"]
    val tn get() = fields["tn"]
    val tr get() = fields["tr"]
}

object UpiQrParser {
    private val intent = Regex("""(?i)^upi://pay/?(?:\?|$)""")
    private val receive = Regex("""(?i)\b(receive|refund|cash\s*back|claim|collect)\b|पैसे\s*(पाने|मिळ|लेने)|रिफंड|कैशबैक|कॅशबॅक|प्राप्त""")
    private fun decode(value: String) = URLDecoder.decode(value, "UTF-8")
    fun parse(raw: String?, caption: String = ""): UpiQr {
        val uri = raw.orEmpty().trim()
        if (!intent.containsMatchIn(uri)) return UpiQr(false, emptyMap(), emptySet())
        val flags = mutableSetOf<String>()
        if (receive.containsMatchIn(caption)) flags += "pay_instead_of_receive"
        val fields = mutableMapOf<String, String>()
        val pairs = uri.substringAfter('?', "").substringBefore('#').split('&', limit = 129)
        if (pairs.size > 128) return UpiQr(true, fields, flags + "invalid_upi")
        try {
            for (pair in pairs) {
                val key = decode(pair.substringBefore('=')).lowercase()
                if (key !in listOf("pa","pn","am","cu","mc","tn","tr")) continue
                if (key in fields) flags += "duplicate_field"
                else fields[key] = decode(pair.substringAfter('=', ""))
            }
        } catch (_: IllegalArgumentException) {
            flags += "invalid_upi"
        }
        val pa = fields["pa"].orEmpty()
        if (!Regex("""[a-zA-Z0-9_.-]+@[a-zA-Z0-9][a-zA-Z0-9.-]*""").matches(pa) ||
            Regex("""(?i)^(\d{10,}|(refund|cashback|kyc|support)[\d._-]*)@""").containsMatchIn(pa))
            flags += "unverified_vpa"
        fields["am"]?.let {
            flags += "prefilled_amount"
            if (!Regex("""[0-9]+(\.[0-9]{1,2})?""").matches(it)) flags += "invalid_amount"
        }
        if ("cu" in fields && fields["cu"] != "INR") flags += "invalid_currency"
        return UpiQr(true, fields, flags)
    }
}
