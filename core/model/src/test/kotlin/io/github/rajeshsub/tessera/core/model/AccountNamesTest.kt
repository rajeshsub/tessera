package io.github.rajeshsub.tessera.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountNamesTest {
    private fun names(
        label: String,
        issuer: String?,
    ) = AccountNames.of(label, issuer).let { it.service to it.account }

    @Test fun serviceIsNamedOnce() {
        assertEquals("Example" to "alice", names("Example:alice", "Example"))
        assertEquals("Example" to "alice", names("example: alice", "Example"))
        assertEquals("Example" to "alice", names("Example:alice", null))
        assertEquals("Example" to "alice", names("alice", "Example"))
    }

    @Test fun colonOfTheAccountsOwnNameStays() {
        assertEquals("Example" to "team:alice", names("team:alice", "Example"))
        assertEquals("Example" to "team:alice", names("Example:team:alice", "Example"))
    }

    @Test fun oneNameIsEnough() {
        assertEquals("" to "alice", names("alice", ""))
        assertEquals("Example" to "", names("", "Example"))
        assertEquals("" to ":alice", names(":alice", null))
    }

    @Test fun titleIsNeverEmpty() {
        val account = Account(id = "a", type = OtpType.TOTP, label = "alice", issuer = null, secret = ByteArray(1))
        assertEquals("alice" to "", account.title to account.subtitle)
        val both = account.copy(issuer = "Example")
        assertEquals("Example" to "alice", both.title to both.subtitle)
    }
}
