package io.github.rajeshsub.tessera.data.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class PassphraseBytesTest {
    @Test fun comesBackTheSameAtEveryLength() {
        (0..200).forEach { length ->
            val passphrase = CharArray(length) { 'a' + it % 26 }
            assertArrayEquals("$length", passphrase, PassphraseBytes.decode(PassphraseBytes.encode(passphrase)))
        }
    }

    @Test fun comesBackTheSameBeyondAscii() {
        val passphrase = "caf\u00e9 \u5bb6 \ud83c\udfe0 correct horse battery".toCharArray()
        assertArrayEquals(passphrase, PassphraseBytes.decode(PassphraseBytes.encode(passphrase)))
    }

    @Test fun isPlainUtf8WithNothingAdded() {
        assertArrayEquals(
            "correct horse battery".toByteArray(),
            PassphraseBytes.encode("correct horse battery".toCharArray()),
        )
    }
}
