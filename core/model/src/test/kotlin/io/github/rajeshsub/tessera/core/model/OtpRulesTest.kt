package io.github.rajeshsub.tessera.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpRulesTest {
    private val totp =
        Account(id = "a", type = OtpType.TOTP, label = "alice", issuer = null, secret = ByteArray(20) { 1 })

    @Test fun ordinaryAccountHasNoProblem() = assertNull(totp.problem())

    @Test fun emptyKeyIsAProblem() = assertEquals(OtpProblem.NO_KEY, totp.copy(secret = ByteArray(0)).problem())

    @Test fun shortKeyIsAllowed() = assertNull(totp.copy(secret = ByteArray(1)).problem())

    @Test fun sixToEightDigitsAreAllowed() {
        assertEquals(OtpProblem.DIGITS, totp.copy(digits = 5).problem())
        (6..8).forEach { assertNull(totp.copy(digits = it).problem()) }
        assertEquals(OtpProblem.DIGITS, totp.copy(digits = 9).problem())
    }

    @Test fun periodMustBePositive() {
        assertEquals(OtpProblem.PERIOD, totp.copy(period = 0).problem())
        assertEquals(OtpProblem.PERIOD, totp.copy(period = -30).problem())
        assertNull(totp.copy(period = 1).problem())
    }

    @Test fun counterAccountNeedsNoPeriodButACounterFromZero() {
        val hotp = totp.copy(type = OtpType.HOTP, period = 0)
        assertNull(hotp.problem())
        assertEquals(OtpProblem.COUNTER, hotp.copy(counter = -1).problem())
        assertEquals(OtpProblem.COUNTER, hotp.copy(counter = Long.MAX_VALUE).problem())
    }
}
