package com.metawiz.securedot

import com.metawiz.securedot.service.*
import com.metawiz.securedot.security.*
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.Protection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LiveProtectionTest {
    private val rules = Rules { File("src/main/assets", it).readText() }
    private val engine = SecurityEngine(rules)
    private val opts = Options(mode = Protection.SCREEN, liveServer = true)
    private val wa = "com.whatsapp"
    private var time = 0L
    private var predictions = 0
    private var calls = 0
    private var remote: Hit? = null
    private var gate = "suspicious_escalate"
    private val scanner = LiveScanner(engine, { _, clean, _, _ ->
        assertFalse(clean.contains("987654"))
        predictions++
        gate
    }, { local, tags, channel, options ->
        assertTrue(local.urls.isEmpty())
        val body = LivePolicy.summarize(local, tags, channel, options.lang).toString()
        for (secret in listOf("private", "987654", "sb1", "user@", "example.org"))
            assertFalse(body.contains(secret))
        calls++
        remote
    }, { time })

    @Test fun exactAllowlistAndPermissions() {
        val xml = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val element = xml.parse(File("src/main/res/xml/accessibility_service_config.xml")).documentElement
        val apps = element.getAttribute("android:packageNames").split(",")
        assertEquals(5, apps.size)
        assertEquals(setOf(wa,"com.whatsapp.w4b","com.android.chrome","org.telegram.messenger",
            "com.google.android.apps.messaging"), apps.toSet())
        assertEquals(apps.toSet(), LivePolicy.screens)
        assertEquals(setOf(wa,"com.whatsapp.w4b","com.google.android.apps.messaging"), LivePolicy.notifications)
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertFalse("SYSTEM_ALERT_WINDOW" in manifest || "READ_SMS" in manifest)
        assertTrue("BIND_ACCESSIBILITY_SERVICE" in manifest && "BIND_NOTIFICATION_LISTENER_SERVICE" in manifest)
    }

    @Test fun blockedAppsInputsAndModes() = runBlocking {
        for (pkg in listOf("com.bank.app","com.whatsapp.fake","com.google.android.apps.photos",
            "com.password.manager","com.google.android.apps.nbu.paisa.user")) {
            assertNull(scanner.scan(pkg, mutableListOf(Visible("https://sb1.xyz", 5)), opts) { _, _ -> fail() })
        }
        for (o in listOf(opts.copy(mode=Protection.OFF), opts.copy(live=false),
            opts.copy(mode=Protection.NOTIFICATIONS))) {
            assertNull(scanner.scan(LivePolicy.CHROME, mutableListOf(Visible("https://sb1.xyz", 5)), o) { _, _ -> fail() })
        }
        assertTrue(LivePolicy.blocked("",true))
        for (id in listOf("pin_entry","password","incognito","gallery","credential","otp_input"))
            assertTrue(LivePolicy.blocked(id,false))
        for (input in listOf("Enter UPI PIN","Enter your password","Enter OTP","net banking"))
            assertTrue(LivePolicy.sensitiveText(input))
        assertEquals(0, calls)
        assertEquals(0, predictions)
    }

    @Test fun safeChatStaysIdleAndExpires() = runBlocking {
        gate = "safe_ignore"
        repeat(2) {
            val batch = mutableListOf(Visible("Meet for lunch?", 1))
            assertNull(scanner.scan(wa, batch, opts) { hit, busy -> assertNull(hit); assertFalse(busy) })
            assertTrue(batch.isEmpty())
        }
        assertEquals(1, predictions)
        time = 30_001L
        scanner.scan(wa, mutableListOf(Visible("Meet for lunch?", 2)), opts) { _, _ -> }
        assertEquals(2, predictions)
        assertEquals(0, calls)
    }

    @Test fun cachedThreatFollowsNewBounds() = runBlocking {
        val text = "Update KYC now https://sb1-kyc-update.xyz/private"
        val events = mutableListOf<Int>()
        for (y in listOf(90,300)) {
            val result = scanner.scan(wa, mutableListOf(Visible(text,y)),opts) { alert, _ ->
                if (alert != null) events += calls
            }
            assertEquals(y, result?.position)
            assertEquals("fake_kyc", result?.hit?.type)
            assertTrue(result!!.hit.score >= 95)
        }
        assertEquals(0,events.first())
        assertEquals(1,calls)
    }

    @Test fun qrFloorPrecedesRemoteAndCannotBeReduced() = runBlocking {
        remote = Hit("phishing_url",60,emptySet())
        val value = "Scan to receive ₹2000 upi://pay?pa=user@private&am=2000"
        val hit = scanner.scan(wa, mutableListOf(Visible(value,1)),opts) { _, _ -> }
        assertEquals("qr_pay_trap",hit?.hit?.type)
        assertEquals(100,hit?.hit?.score)
        assertEquals(1,calls)
    }

    @Test fun offlineChromeAndSignalOptOut() = runBlocking {
        val result = scanner.scan(LivePolicy.CHROME, mutableListOf(Visible("https://sb1.bank.in",3)),
            opts.copy(liveServer=false)) { _, _ -> }
        assertEquals("phishing_url", result?.hit?.type)
        assertEquals(0,calls)
    }

    @Test fun amberAndSignalOnlyEscalation() = runBlocking {
        val states = mutableListOf<Boolean>()
        remote = Hit("fake_customer_care",88,setOf("server_review"))
        val hit = scanner.scan(wa,mutableListOf(Visible("Urgent support OTP 987654 private",9)),opts) {
            _, analyzing -> states += analyzing
        }
        assertTrue(states.first())
        assertFalse(states.last())
        assertEquals(88,hit?.hit?.score)
        assertEquals(1,calls)
    }

    @Test fun payloadHasNoFreeText() {
        val secret = "private@upi"
        val payload = LivePolicy.summarize(Analysis(secret,65,setOf(secret),listOf(secret)),setOf(secret),secret,secret)
        assertFalse(payload.toString().contains(secret))
        assertEquals(emptyList<String>(),payload["urls"])
        assertNull(payload["upi_payload"])
    }

    @Test fun lruEvictionAndViewportClamp() {
        val checks = RecentChecks { time }
        repeat(128) { checks.put(it.toString(),null) }
        assertNotNull(checks.get("0"))
        checks.put("128",null)
        assertNull(checks.get("1"))
        assertNotNull(checks.get("0"))
        assertEquals(106,anchorY(50,100,40,500,6))
        assertEquals(404,anchorY(450,480,40,500,6))
        assertEquals(0,anchorY(-12,500,400,500,6))
        assertEquals(460,anchorY(600,700,40,500,6))
    }
}
