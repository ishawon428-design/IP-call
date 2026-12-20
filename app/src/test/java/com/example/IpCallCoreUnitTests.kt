package com.example

import com.example.core.common.PhoneNumberHelper
import com.example.core.security.SecureLogger
import com.example.data.remote.BalanceProvider
import com.example.sip.model.SipCodec
import com.example.sip.protocol.DigestAuth
import com.example.sip.protocol.G711Codec
import com.example.sip.protocol.SdpHelper
import com.example.sip.protocol.SipMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IpCallCoreUnitTests {

    @Test
    fun `sip message parser handles standard and compact headers`() {
        val raw = "SIP/2.0 401 Unauthorized\r\n" +
            "v: SIP/2.0/UDP 10.0.0.2:5060;branch=z9hG4bK123\r\n" +
            "f: <sip:1001@pbx.example.com>;tag=abc\r\n" +
            "t: <sip:1001@pbx.example.com>;tag=xyz\r\n" +
            "i: call-99@ipcall\r\n" +
            "CSeq: 2 REGISTER\r\n" +
            "WWW-Authenticate: Digest realm=\"asterisk\", nonce=\"123456\", algorithm=MD5, qop=\"auth\"\r\n" +
            "l: 0\r\n\r\n"
        val msg = SipMessage.parse(raw)
        assertNotNull(msg)
        assertTrue(msg!!.isResponse)
        assertEquals(401, msg.statusCode)
        assertEquals("call-99@ipcall", msg.callId())
        assertEquals("REGISTER", msg.cseqMethod())
        assertEquals(2, msg.cseqNumber())
        assertEquals("abc", msg.fromTag())
        assertEquals("xyz", msg.toTag())

        val challenge = DigestAuth.parseChallenge(msg.header("WWW-Authenticate")!!)
        assertNotNull(challenge)
        assertEquals("asterisk", challenge!!.realm)
        assertEquals("123456", challenge.nonce)
        assertEquals("auth", challenge.qop)
    }

    @Test
    fun `digest auth builds valid md5 header without leaking plaintext password`() {
        val ch = DigestAuth.Challenge(realm = "voip.test", nonce = "deadbeef", algorithm = "MD5", qop = "auth")
        val header = DigestAuth.buildAuthorizationHeader(
            challenge = ch,
            username = "alice",
            password = "SuperSecretPassword!",
            method = "REGISTER",
            uri = "sip:voip.test"
        )
        assertTrue(header.startsWith("Digest "))
        assertTrue(header.contains("username=\"alice\""))
        assertTrue(header.contains("realm=\"voip.test\""))
        assertTrue(header.contains("response=\""))
        assertFalse(header.contains("SuperSecretPassword!"))
    }

    @Test
    fun `sdp offer and remote answer round trip negotiates pcmu`() {
        val offer = SdpHelper.buildAudioOffer("192.168.1.50", 40000, listOf(SipCodec.PCMU, SipCodec.PCMA))
        assertTrue(offer.contains("m=audio 40000 RTP/AVP 0 8 101"))
        val parsed = SdpHelper.parseRemoteSdp(offer)
        assertNotNull(parsed)
        assertEquals("192.168.1.50", parsed!!.remoteIp)
        assertEquals(40000, parsed.remotePort)
        assertEquals(SipCodec.PCMU, parsed.negotiatedCodec)
        assertFalse(parsed.isHold)
    }

    @Test
    fun `g711 mulaw and alaw codecs round trip audio samples accurately`() {
        val samples = shortArrayOf(0, 500, -500, 4000, -4000, 12000, -12000)
        for (s in samples) {
            val u = G711Codec.linearToMulaw(s)
            val backU = G711Codec.mulawToLinear(u)
            val a = G711Codec.linearToAlaw(s)
            val backA = G711Codec.alawToLinear(a)
            assertTrue("mulaw error too high for $s -> $backU", kotlin.math.abs(s - backU) <= 1024)
            assertTrue("alaw error too high for $s -> $backA", kotlin.math.abs(s - backA) <= 1024)
        }
    }

    @Test
    fun `t9 search and emergency number detection work correctly`() {
        assertTrue(PhoneNumberHelper.matchesT9("Alice Johnson", "+15551234567", "25423"))
        assertTrue(PhoneNumberHelper.matchesT9("Bob Smith", "+15559876543", "9876"))
        assertFalse(PhoneNumberHelper.matchesT9("Alice Johnson", "+15551234567", "99999"))
        assertTrue(PhoneNumberHelper.isEmergencyNumber("911"))
        assertTrue(PhoneNumberHelper.isEmergencyNumber("112"))
        assertFalse(PhoneNumberHelper.isEmergencyNumber("+15551234567"))
        assertEquals("01:05", PhoneNumberHelper.formatDuration(65))
        assertEquals("01:01:01", PhoneNumberHelper.formatDuration(3661))
    }

    @Test
    fun `balance provider parses nested json and refuses missing balance`() {
        val provider = BalanceProvider()
        val ok = provider.parseJsonBalance(
            """{"data":{"credit":14.75,"currency":"USD","remaining":"140 mins"}}""",
            "data.credit",
            "data.currency",
            "data.remaining"
        )
        assertEquals(14.75, ok.amount!!, 0.001)
        assertEquals("USD", ok.currency)
        assertEquals("140 mins", ok.remainingCreditText)

        val missing = provider.parseJsonBalance("""{"status":"ok"}""", "balance", "currency", "")
        assertTrue(missing.unavailable)
        assertEquals(null, missing.amount)
    }

    @Test
    fun `secure logger redacts passwords and authorization headers`() {
        val raw = "Authorization: Digest username=\"u\", response=\"abcdef\" password=mySecret123"
        val redacted = SecureLogger.redact(raw)
        assertFalse(redacted.contains("mySecret123"))
        assertFalse(redacted.contains("abcdef"))
        assertTrue(redacted.contains("[REDACTED]"))
    }
}
