package io.github.rajeshsub.tessera.core.otp

import io.github.rajeshsub.tessera.core.model.OtpAlgorithm
import io.github.rajeshsub.tessera.core.model.OtpType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpAuthUriTest {
    // "Hello!..." secret: JBSWY3DPEHPK3PXP
    private val expectedSecret = Base32.decode("JBSWY3DPEHPK3PXP")

    @Test fun parseTotpMinimal() {
        val p = OtpAuthUri.parse("otpauth://totp/alice@example.com?secret=JBSWY3DPEHPK3PXP")!!
        assertEquals(OtpType.TOTP, p.type)
        assertArrayEquals(expectedSecret, p.secret)
        assertEquals("alice@example.com", p.label)
        assertNull(p.issuer)
        assertEquals(6, p.digits)
        assertEquals(30, p.period)
        assertEquals(OtpAlgorithm.SHA1, p.algorithm)
    }

    @Test fun parseTotpFull() {
        val uri =
            "otpauth://totp/Example%3Aalice%40example.com" +
                "?secret=JBSWY3DPEHPK3PXP&issuer=Example&algorithm=SHA256&digits=8&period=60"
        val p = OtpAuthUri.parse(uri)!!
        assertEquals(OtpType.TOTP, p.type)
        assertEquals("Example:alice@example.com", p.label)
        assertEquals("Example", p.issuer)
        assertEquals(OtpAlgorithm.SHA256, p.algorithm)
        assertEquals(8, p.digits)
        assertEquals(60, p.period)
    }

    @Test fun parseHotp() {
        val p = OtpAuthUri.parse("otpauth://hotp/bob?secret=JBSWY3DPEHPK3PXP&counter=42")!!
        assertEquals(OtpType.HOTP, p.type)
        assertEquals(42L, p.counter)
    }

    @Test fun parseIssuerPrefix() {
        // Label may be "Issuer:account" -- issuer extracted from prefix if not in query param
        val p = OtpAuthUri.parse("otpauth://totp/Acme%3Ajane?secret=JBSWY3DPEHPK3PXP")!!
        assertEquals("Acme:jane", p.label)
        assertEquals("Acme", p.issuer)
    }

    @Test fun caseInsensitiveAlgorithm() {
        val p = OtpAuthUri.parse("otpauth://totp/x?secret=JBSWY3DPEHPK3PXP&algorithm=sha512")!!
        assertEquals(OtpAlgorithm.SHA512, p.algorithm)
    }

    @Test fun returnsNullOnBadScheme() = assertNull(OtpAuthUri.parse("https://example.com"))

    @Test fun returnsNullOnMissingSecret() = assertNull(OtpAuthUri.parse("otpauth://totp/alice"))

    @Test fun returnsNullOnInvalidSecret() = assertNull(OtpAuthUri.parse("otpauth://totp/alice?secret=!!!INVALID"))

    @Test fun returnsNullOnNoSlashAfterType() = assertNull(OtpAuthUri.parse("otpauth://totpnoslash"))

    @Test fun returnsNullOnQueryParamWithoutEquals() =
        assertNull(OtpAuthUri.parse("otpauth://totp/alice?secretJBSWY3DPEHPK3PXP"))

    @Test fun returnsNullOnInvalidPercentEncoding() =
        assertNull(OtpAuthUri.parse("otpauth://totp/%ZZ?secret=JBSWY3DPEHPK3PXP"))

    @Test fun returnsNullOnUnknownType() = assertNull(OtpAuthUri.parse("otpauth://steam/alice?secret=JBSWY3DPEHPK3PXP"))

    @Test fun usesDefaultsOnlyForWhatIsAbsent() {
        val p = OtpAuthUri.parse("otpauth://totp/alice?secret=JBSWY3DPEHPK3PXP&digits=&period=")!!
        assertEquals(6, p.digits)
        assertEquals(30, p.period)
    }

    @Test fun refusesWhatItDoesNotKnowWithTheReason() {
        val base = "otpauth://totp/alice?secret=JBSWY3DPEHPK3PXP"
        val cases =
            mapOf(
                "https://example.org" to OtpUriRefusal.NOT_AN_ACCOUNT,
                "otpauth://steam/alice?secret=JBSWY3DPEHPK3PXP" to OtpUriRefusal.NOT_AN_ACCOUNT,
                "otpauth://totp/%ZZ?secret=JBSWY3DPEHPK3PXP" to OtpUriRefusal.NOT_AN_ACCOUNT,
                "otpauth://totp/alice" to OtpUriRefusal.NO_KEY,
                "otpauth://totp/alice?secret=" to OtpUriRefusal.NO_KEY,
                "otpauth://totp/alice?secret=1111" to OtpUriRefusal.BAD_KEY,
                "$base&algorithm=MD5" to OtpUriRefusal.ALGORITHM,
                "$base&digits=9" to OtpUriRefusal.DIGITS,
                "$base&digits=six" to OtpUriRefusal.DIGITS,
                "$base&period=0" to OtpUriRefusal.PERIOD,
                "$base&period=soon" to OtpUriRefusal.PERIOD,
                "otpauth://hotp/alice?secret=JBSWY3DPEHPK3PXP&counter=-1" to OtpUriRefusal.COUNTER,
            )
        cases.forEach { (uri, reason) -> assertEquals(uri, OtpUriResult.Refused(reason), OtpAuthUri.read(uri)) }
    }

    @Test fun plusSignInTheNameStaysAPlusSign() {
        val p = OtpAuthUri.parse("otpauth://totp/me+shop@example.org?secret=JBSWY3DPEHPK3PXP&issuer=My+Shop")!!
        assertEquals("me+shop@example.org", p.label)
        assertEquals("My Shop", p.issuer)
    }

    @Test fun schemeAndTypeInCapitals() {
        assertEquals("alice", OtpAuthUri.parse("OTPAUTH://TOTP/alice?SECRET=JBSWY3DPEHPK3PXP")!!.label)
    }
}
