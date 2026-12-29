package io.github.rajeshsub.tessera.data.vault

import io.github.rajeshsub.tessera.core.model.OtpAlgorithm
import io.github.rajeshsub.tessera.core.model.OtpType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.util.Base64
import java.util.Random

class OtpMigrationParserTest {
    private fun batch(link: String) = (OtpMigrationParser.read(link) as MigrationRead.Batch).batch

    private fun account(entry: ByteArray) = batch(exportLink(entry)).accounts.single()

    /** The sample from the README of github.com/dim13/otpauth, so not made by us. */
    @Test fun readsASampleMadeBySomeoneElse() {
        val sample =
            "otpauth-migration://offline?data=CjEKCkhlbGxvId6tvu8SGEV4YW1wbGU6YWxpY2VAZ29vZ2xlLmNvbRoHRXhhbXBsZTAC"
        val account = batch(sample).accounts.single()
        assertEquals(OtpType.TOTP, account.type)
        assertEquals("Example", account.issuer)
        assertEquals("Example:alice@google.com", account.label)
        assertEquals(6, account.digits)
        assertEquals(OtpAlgorithm.SHA1, account.algorithm)
        assertEquals("48656c6c6f21deadbeef", account.secret.joinToString("") { "%02x".format(it) })
    }

    @Test fun ordinaryAccountIsTimeBasedWithSixDigits() {
        val account = account(exportEntry())
        assertEquals(OtpType.TOTP, account.type)
        assertEquals(6, account.digits)
        assertEquals(30, account.period)
        assertEquals("alice@example.org", account.label)
        assertEquals("Example", account.issuer)
        assertArrayEquals("Hello!".toByteArray(), account.secret)
    }

    @Test fun digitsAndTypeAreNotMixedUp() {
        val eightDigits = account(exportEntry(digits = EIGHT_DIGITS, type = TOTP))
        assertEquals(8 to OtpType.TOTP, eightDigits.digits to eightDigits.type)
        val counterBased = account(exportEntry(digits = SIX_DIGITS, type = HOTP, counter = 5))
        assertEquals(6 to OtpType.HOTP, counterBased.digits to counterBased.type)
        assertEquals(5L, counterBased.counter)
    }

    @Test fun algorithmIsKept() = assertEquals(OtpAlgorithm.SHA256, account(exportEntry(algorithm = SHA256)).algorithm)

    @Test fun emptyIssuerIsNoIssuer() = assertNull(account(exportEntry(issuer = "")).issuer)

    @Test fun everyAccountGetsItsOwnId() {
        val accounts = batch(exportLink(exportEntry(), exportEntry())).accounts
        assertNotEquals(accounts[0].id, accounts[1].id)
    }

    @Test fun entriesItCannotUseAreNamedNotDropped() {
        val batch =
            batch(
                exportLink(
                    exportEntry(name = "good"),
                    exportEntry(name = "no key", key = ByteArray(0)),
                    exportEntry(name = "md5", algorithm = MD5),
                    exportEntry(name = "digits", digits = 9),
                    exportEntry(name = "type", type = 0),
                    exportEntry(name = "counter", type = HOTP, counter = -1),
                ),
            )
        assertEquals(listOf("good"), batch.accounts.map { it.label })
        assertEquals(
            listOf(
                RefusedEntry("no key", RefusedReason.NO_KEY),
                RefusedEntry("md5", RefusedReason.ALGORITHM),
                RefusedEntry("digits", RefusedReason.DIGITS),
                RefusedEntry("type", RefusedReason.TYPE),
                RefusedEntry("counter", RefusedReason.COUNTER),
            ),
            batch.refused,
        )
    }

    @Test fun partNumbersAreRead() {
        val batch = batch(exportLink(exportEntry(), size = 3, index = 1, id = -5))
        assertEquals(Triple(3, 1, -5), Triple(batch.size, batch.index, batch.id))
    }

    @Test fun otherTextIsNotAnExport() {
        listOf("", "otpauth://totp/x?secret=ABC", "https://example.org").forEach {
            assertEquals(MigrationRead.NotAnExport, OtpMigrationParser.read(it))
        }
    }

    @Test fun brokenExportsAreUnreadable() {
        val lengthPastTheEnd = byteArrayOf(0x0A, 0x7F, 1)
        val negativeLength = ProtoWriter().number(1, 0).build() + byteArrayOf(0x12, -1, -1, -1, -1, 0x0F)
        val endlessNumber = ByteArray(40) { -1 }
        val unknownWireType = byteArrayOf(0x0B)
        listOf(
            "otpauth-migration://offline",
            "otpauth-migration://offline?data=",
            "otpauth-migration://offline?data=!!!bad!!!",
            "otpauth-migration://offline?data=%ZZ",
            linkFor(lengthPastTheEnd),
            linkFor(negativeLength),
            linkFor(endlessNumber),
            linkFor(unknownWireType),
            exportLink(),
            exportLink(exportEntry(), size = 3, index = 3),
            exportLink(exportEntry(), size = 0),
            exportLink(exportEntry(), size = 1_000_000),
        ).forEach { assertEquals(it, MigrationRead.Unreadable, OtpMigrationParser.read(it)) }
    }

    /** Hostile codes: whatever the bytes, it answers, and soon. */
    @Test(timeout = 20_000)
    fun damagedExportsNeverCrashOrHang() {
        val random = Random(20261229)
        val good =
            java.util.Base64.getDecoder().decode(
                URLDecoder.decode(
                    exportLink(exportEntry(), exportEntry(type = HOTP)).substringAfter("data="),
                    "UTF-8",
                ),
            )
        repeat(200_000) {
            val bytes = good.copyOf(random.nextInt(good.size + 1))
            repeat(random.nextInt(4)) {
                if (bytes.isNotEmpty()) {
                    bytes[random.nextInt(bytes.size)] =
                        random.nextInt().toByte()
                }
            }
            val read = OtpMigrationParser.read(linkFor(bytes))
            assertTrue(read is MigrationRead.Batch || read == MigrationRead.Unreadable)
        }
    }
}
