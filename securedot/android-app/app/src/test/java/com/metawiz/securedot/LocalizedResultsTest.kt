package com.metawiz.securedot

import com.google.gson.Gson
import com.metawiz.securedot.data.AlertSummary
import com.metawiz.securedot.security.Rules
import com.metawiz.securedot.ui.strings.LocalizedStrings
import com.metawiz.securedot.ui.strings.localizedAction
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LocalizedResultsTest {
    @Test fun everyBundledActionAndCategoryHasALocalLabel() {
        val rules = Rules { File("src/main/assets", it).readText() }
        for ((type, actions) in rules.actions) {
            for (lang in listOf("mr", "hi")) {
                val title = LocalizedStrings.scamLabel(type, lang)
                assertTrue("$lang: $type", title.any { it in '\u0900'..'\u097f' })
                for (action in actions) {
                    assertEquals(action, localizedAction(action, "en"))
                    assertTrue("$lang: $action", localizedAction(action, lang).any { it in '\u0900'..'\u097f' })
                }
            }
        }
    }

    @Test fun olderActivityEntriesRemainReadableAndNewUncertaintyIsRetained() {
        val gson = Gson()
        val old = """{"scamType":"fake_kyc","riskScore":82,"source":"local","timestampMs":1234}"""
        val result = gson.fromJson(old, AlertSummary::class.java)
        assertEquals(AlertSummary("fake_kyc", 82, "local", 1234), result)
        val review = result.copy(scamType = "legitimate", uncertain = true)
        assertEquals(review, gson.fromJson(gson.toJson(review), AlertSummary::class.java))
    }

    @Test fun everyEngineFlagHasALocalLabel() {
        val flags = listOf(
            "pay_instead_of_receive", "bank_lookalike", "kyc_link", "ip_literal",
            "userinfo", "unverified_helpline", "suspicious_tld", "shortener",
            "invalid_host", "unverified_vpa", "invalid_upi", "duplicate_field",
            "invalid_amount", "invalid_currency", "prefilled_amount",
            "arrest_threat", "earnings_promise", "server_review",
        )
        for (flag in flags) {
            assertFalse("en: $flag", LocalizedStrings.flagLabel(flag, "en").contains('_'))
            for (lang in listOf("mr", "hi")) {
                assertTrue("$lang: $flag", LocalizedStrings.flagLabel(flag, lang).any { it in '\u0900'..'\u097f' })
            }
        }
    }
}
