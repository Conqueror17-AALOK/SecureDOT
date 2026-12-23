package com.metawiz.securedot

import com.google.gson.JsonParser
import com.metawiz.securedot.ml.WordPiece
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class TokenizerTest {
    @Test fun phaseThreeWordPieceParity() {
        val meta = JsonParser.parseString(File("src/main/assets/gatekeeper_vocab.json").readText()).asJsonObject
        val tokenizer = WordPiece(meta["vocab"].asJsonObject.entrySet().associate { it.key to it.value.asInt })
        // Reference IDs from the exported Phase 3 vocabulary and Python BERT tokenizer.
        val cases = mapOf(
            "qr: Scan to receive ₹2,000" to intArrayOf(101,185,10128,131,16845,10204,10114,15849,1776,10645,117,10251,102),
            "text: पैसे मिळवण्यासाठी स्कॅन करा." to intArrayOf(101,14180,131,885,15469,16204,889,12289,15814,13861,17116,898,15937,18662,11235,14630,11036,119,102),
            "sms: अपने बैंक की जाँच करें।" to intArrayOf(101,16352,10107,131,15518,887,17778,10725,15779,15945,15125,14630,16434,920,102),
            "text: OTP kisi ko mat dena!" to intArrayOf(101,14180,131,152,16250,16203,10116,11073,15336,17063,106,102)
        )
        for ((input, expected) in cases) assertArrayEquals(input, expected.copyOf(64), tokenizer.ids(input))
        assertEquals(102, tokenizer.ids("test ".repeat(100)).last())
    }
}
