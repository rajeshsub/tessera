package io.github.rajeshsub.tessera.feature.vault.unlock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PassphrasesTest {
    @Test fun easyOnesAreRefused() {
        listOf(
            "aaaaaaaaaaaa",
            "123456789012",
            "abababababab",
            "qwertyuiop123",
            "PasswordPassword1!",
            "tessera-2026",
            "zyxwvutsrqponm",
            "asdfghjklzxcvbnm",
        ).forEach {
            assertEquals(
                it,
                "This one is easy to guess. Try four words that don't belong together.",
                problemWithPassphrase(it),
            )
        }
    }

    @Test fun shortOnesSayHowShort() {
        assertEquals("Type a passphrase first.", problemWithPassphrase(""))
        assertEquals("It has 11 characters and needs at least 12.", problemWithPassphrase("lamp river "))
    }

    @Test fun goodOnesPass() {
        listOf(
            "lamp river fourteen cake",
            "xk7!Qp0-vM2z",
            "correct horse battery staple",
            "மழை நதி விளக்கு கதவு",
        ).forEach {
            assertNull(it, problemWithPassphrase(it))
        }
    }
}
