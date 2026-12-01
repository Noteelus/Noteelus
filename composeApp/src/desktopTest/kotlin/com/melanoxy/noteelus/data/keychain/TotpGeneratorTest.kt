package com.melanoxy.noteelus.data.keychain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TotpGeneratorTest {

    // RFC 6238 Appendix B test secret ("12345678901234567890" = GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ)
    private val rfcSha1Secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

    // 32 bytes for SHA256 ("12345678901234567890123456789012")
    private val rfcSha256Secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZA===="

    // 64 bytes for SHA512 ("1234567890123456789012345678901234567890123456789012345678901234")
    private val rfcSha512Secret =
        "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNA="

    @Test
    fun rfc6238VectorsMatchOfficialSpec() {
        val sha1 = TotpConfig(rfcSha1Secret, TotpAlgorithm.SHA1, digits = 8, periodSeconds = 30)
        assertEquals("94287082", TotpGenerator.generateTotp(sha1, 59L)?.code)
        assertEquals("07081804", TotpGenerator.generateTotp(sha1, 1111111109L)?.code)
        assertEquals("14050471", TotpGenerator.generateTotp(sha1, 1111111111L)?.code)
        assertEquals("89005924", TotpGenerator.generateTotp(sha1, 1234567890L)?.code)
        assertEquals("69279037", TotpGenerator.generateTotp(sha1, 2000000000L)?.code)

        val sha256 = TotpConfig(rfcSha256Secret, TotpAlgorithm.SHA256, digits = 8, periodSeconds = 30)
        assertEquals("46119246", TotpGenerator.generateTotp(sha256, 59L)?.code)
        assertEquals("91819424", TotpGenerator.generateTotp(sha256, 1234567890L)?.code)

        val sha512 = TotpConfig(rfcSha512Secret, TotpAlgorithm.SHA512, digits = 8, periodSeconds = 30)
        assertEquals("90693936", TotpGenerator.generateTotp(sha512, 59L)?.code)
        assertEquals("93441116", TotpGenerator.generateTotp(sha512, 1234567890L)?.code)
    }

    @Test
    fun parseBareSecretAndOtpAuthUri() {
        val bare = TotpGenerator.parseTotpInput("jbsw y3dp-ehpk 3pxp")
        assertNotNull(bare)
        assertEquals("JBSWY3DPEHPK3PXP", bare.secretBase32)
        assertEquals(TotpAlgorithm.SHA1, bare.algorithm)
        assertEquals(6, bare.digits)
        assertEquals(30, bare.periodSeconds)

        val uri = TotpGenerator.parseTotpInput(
            "otpauth://totp/GitHub:alice%40example.com?secret=JBSWY3DPEHPK3PXP&issuer=GitHub&algorithm=SHA256&digits=6&period=30"
        )
        assertNotNull(uri)
        assertEquals("JBSWY3DPEHPK3PXP", uri.secretBase32)
        assertEquals(TotpAlgorithm.SHA256, uri.algorithm)
        assertEquals("GitHub", uri.issuer)
        assertEquals("alice@example.com", uri.account)

        assertNull(TotpGenerator.parseTotpInput("not-base32-!@#"))
        assertNull(TotpGenerator.parseTotpInput("otpauth://hotp/Test?secret=JBSWY3DPEHPK3PXP"))
    }

    @Test
    fun formattingAndCountdownWorkAcrossWindowBoundaries() {
        val config = TotpConfig("JBSWY3DPEHPK3PXP", digits = 6, periodSeconds = 30)
        val atStart = TotpGenerator.generateTotp(config, 300L)
        assertNotNull(atStart)
        assertEquals(30, atStart.remainingSeconds)
        assertTrue(atStart.formatted.matches(Regex("""\d{3} \d{3}""")))

        val atEnd = TotpGenerator.generateTotp(config, 329L)
        assertNotNull(atEnd)
        assertEquals(1, atEnd.remainingSeconds)
        assertEquals(atStart.code, atEnd.code)
    }
}
