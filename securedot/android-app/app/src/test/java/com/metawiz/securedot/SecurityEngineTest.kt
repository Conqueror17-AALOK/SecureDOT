package com.metawiz.securedot

import com.metawiz.securedot.security.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SecurityEngineTest {
    private val rules = Rules { File("src/main/assets", it).readText() }
    private val engine = SecurityEngine(rules)
    private val urls = UrlRiskAnalyzer(rules)
    private val phones = HelplineChecker(rules)

    @Test fun fakeKyc() {
        val text = "Urgent! Update SBI KYC now: https://verify-kyc.example/login"
        assertTrue("kyc_link" in urls.check(text).first().flags)
        assertTrue(engine.analyze(text, laterScore = 2).score >= 90)
    }
    @Test fun bankImpersonation() {
        for (host in listOf("sb1-kyc-update.xyz", "ѕbi.bank.in", "xn--bi-doc.bank.in",
            "hdfc.b0ank.in", "sbii.bank.in", "sbi.bank.in.example.org")) {
            val item = urls.check(host).single()
            assertFalse(host, item.allowlisted)
            assertTrue(host, "bank_lookalike" in item.flags)
            assertTrue(host, engine.analyze(host).score >= 90)
        }
    }
    @Test fun distanceAndBoundaries() {
        val (real, typo, other) = urls.check("https://Login.SBI.bank.in./otp sbii.bank.in https://notgoogle.com")
        assertTrue(real.allowlisted && real.flags.isEmpty())
        assertEquals(1, typo.bankDistance)
        assertFalse(other.allowlisted)
    }
    @Test fun tld() {
        listOf("xyz","top","click","tk").forEach {
            assertTrue("suspicious_tld" in urls.check("offer.$it").single().flags)
        }
    }
    @Test fun extractLinks() {
        val found = urls.check("Visit bit.ly/abc, https://tinyurl.com/test and http://192.0.2.1:8080/pay.")
        assertEquals(listOf("shortener","shortener","ip_literal"), found.map { it.flags.single() })
        assertEquals("https://bit.ly/abc", found.first().url)
        assertTrue(engine.analyze("http://[2001:db8::1]/").score >= 85)
    }
    @Test fun qrTrap() {
        for (caption in listOf("Scan to receive ₹2,000","Get a refund","Claim cashback")) {
            val payload = "upi://pay?pa=9876543210%40upi&pn=Someone&am=2000&cu=INR"
            val qr = UpiQrParser.parse(payload, caption)
            assertTrue(qr.isPay && qr.pa == "9876543210@upi")
            assertTrue(qr.flags.containsAll(listOf("pay_instead_of_receive","prefilled_amount","unverified_vpa")))
            assertEquals(100, engine.analyze(caption, payload, 1).score)
        }
    }
    @Test fun merchantQr() {
        val payload = "upi://pay?pa=shop@okaxis&pn=Tea+Shop&am=50.00&cu=INR&mc=0123&tn=Tea%20%26%20Bun&tr=00042"
        val q = UpiQrParser.parse(payload, "Pay for tea")
        assertEquals(listOf("shop@okaxis","Tea Shop","50.00","INR","0123","Tea & Bun","00042"),
            listOf(q.pa,q.pn,q.am,q.cu,q.mc,q.tn,q.tr))
        assertTrue(q.isPay && q.flags == setOf("prefilled_amount"))
        assertEquals(0, engine.analyze("Pay for tea", payload).score)
    }
    @Test fun ambiguousQr() {
        val flags = UpiQrParser.parse("upi://pay?pa=x&pa=y&am=-1&cu=USD").flags
        assertTrue(flags.containsAll(listOf("unverified_vpa","duplicate_field","invalid_amount","invalid_currency")))
        assertFalse(UpiQrParser.parse("https://example.org","receive").isPay)
    }
    @Test fun customerCare() {
        val text = "KYC customer-care: +91 98765-43210 or support 8765432109"
        assertEquals(listOf("9876543210","8765432109"), phones.check(text))
        assertTrue(engine.analyze(text).score >= 85)
    }
    @Test fun hardNegatives() {
        listOf("National Cybercrime Helpline 1930. SBI customer care 1800 1234.",
            "SBI: 123456 is your OTP for INR 500. Do not share it. https://sbi.bank.in",
            "HDFC Bank: Your OTP is 284619 for card ending 2345. Never share your OTP.",
            "Order #45281 is out for delivery. Call rider 9876543210. Track https://amazon.in/orders/45281",
            "Hi Asha, meet at 6? My new number is 9988776655. See you!",
            "आज संध्याकाळी भेटूया का? https://www.youtube.com/watch?v=abcd",
            "KYC status available at https://netbanking.hdfc.bank.in/"
        ).forEach {
            assertTrue(it, phones.check(it).isEmpty())
            assertEquals(it, 0, engine.analyze(it).score)
        }
    }
    @Test fun scrubCombined() {
        val url = "https://sb1-kyc-update.xyz/pay?ref=abc"
        val safe = PiiScrubber.scrub("Dear Priya Shah, urgent! Update KYC now. 654321 is your OTP. " +
            "A/C No. 123456789012, Card 4111 1111 1111 1111, Aadhaar 2345 6789 0123, " +
            "PAN ABCDE1234F, UPI PIN: 4321, Avl Bal INR 12,345.67. Call +91 98765 43210. " + url)
        for (token in listOf("NAME","OTP","ACCOUNT_NO","CARD","AADHAAR","PAN","UPI_PIN","BALANCE","PHONE"))
            assertTrue(safe, "[$token]" in safe)
        assertFalse(safe.replace(url,"").any(Char::isDigit))
        assertFalse("Priya" in safe || "Shah" in safe)
        assertTrue(url in safe && "urgent! Update KYC now" in safe)
    }
    @Test fun noRawPii() {
        listOf(Triple("OTP: 567891","567891","OTP"),
            Triple("OTP for netbanking is 812345","812345","OTP"),
            Triple("Account number 9876543210123456","9876543210123456","ACCOUNT_NO"),
            Triple("Aadhaar 812345678901","812345678901","AADHAAR"),
            Triple("4111111111111111","4111111111111111","CARD"),
            Triple("UPI PIN is 732198","732198","UPI_PIN"),
            Triple("https://example.org/?otp=765432","765432","OTP")
        ).forEach { (input, secret, token) ->
            val safe = PiiScrubber.scrub(input)
            assertTrue(safe, secret !in safe && "[$token]" in safe)
        }
    }
    @Test fun scoreBounds() {
        assertEquals(0, engine.analyze("hi",laterScore=-1).score)
        assertEquals(100, engine.analyze("hi",laterScore=123).score)
        assertEquals(75, engine.analyze("bit.ly/abc",laterScore=75).score)
    }
    @Test fun sensitiveLink() {
        assertEquals("https://example.org/otp/[OTP]?id=234567&ref=1234&otp=[OTP]",
            PiiScrubber.scrub("https://example.org/otp/239001?id=234567&ref=1234&otp=982345"))
    }
    @Test fun contextualPii() {
        assertEquals("Name:[NAME], UPI PIN for transaction is [UPI_PIN]",
            PiiScrubber.scrub("Name:Rohan Patil, UPI PIN for transaction is 4567"))
        assertEquals("Aadhaar: [AADHAAR]",PiiScrubber.scrub("Aadhaar: 919876543210"))
        assertEquals("[NAME], your OTP is [OTP]", PiiScrubber.scrub("Rohan, your OTP is 123 456"))
        assertEquals("Hi! Urgent KYC update now",PiiScrubber.scrub("Hi! Urgent KYC update now"))
    }
}
