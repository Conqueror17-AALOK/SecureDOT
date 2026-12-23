package com.metawiz.securedot

import com.google.gson.JsonParser
import com.metawiz.securedot.audio.AlertScripts
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AlertScriptsTest {
    @Test fun eachResultHasThreeOfflinePrompts() {
        val taxonomy = JsonParser.parseString(File("src/main/assets/scam-taxonomy.json").readText())
        val keys = taxonomy.asJsonObject["scam_types"].asJsonArray.map {
            it.asJsonObject["voice_clip_key"].asString
        }
        for (key in keys + "inconclusive") {
            val lines = listOf("en", "hi", "mr").map { AlertScripts.line(key, it) }
            assertTrue(key, lines.none { it.isNullOrBlank() })
            assertEquals(key, 3, lines.distinct().size)
        }
    }

    @Test fun cautionNeverReadsTheSafePrompt() {
        assertEquals("inconclusive", AlertScripts.key("legitimate", true))
        assertEquals("legitimate", AlertScripts.key("legitimate", false))
        assertEquals("fake_customer_care", AlertScripts.key("fake_customer_care", true))
        assertNull(AlertScripts.line("untrusted", "en"))
    }
}
