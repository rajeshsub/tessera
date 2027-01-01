package io.github.rajeshsub.tessera.data.vault

import io.github.rajeshsub.tessera.core.crypto.KdfParams
import io.github.rajeshsub.tessera.core.crypto.VaultFormat
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.core.model.OtpRules
import io.github.rajeshsub.tessera.core.model.OtpType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.CoroutineContext

/** What happens when the app is left, which locks the vault, at the worst moment. */
class VaultRepositoryLockTest {
    @get:Rule val folder = TemporaryFolder()

    private val passphrase = "correct".toCharArray()
    private val keysHandedOut = mutableListOf<ByteArray>()
    private var whileDeriving: () -> Unit = {}
    private var beforeDiskWork: () -> Unit = {}

    private val disk =
        object : CoroutineDispatcher() {
            override fun dispatch(
                context: CoroutineContext,
                block: Runnable,
            ) {
                beforeDiskWork()
                block.run()
            }
        }

    private fun key(
        passphrase: CharArray,
        @Suppress("UNUSED_PARAMETER") salt: ByteArray,
        @Suppress("UNUSED_PARAMETER") params: KdfParams,
    ): ByteArray {
        whileDeriving()
        return ByteArray(32) { passphrase[it % passphrase.size].code.toByte() }.also(keysHandedOut::add)
    }

    private val file by lazy { File(folder.root, "vault") }
    private var today = 20_000L
    private var timesReplaced = 0
    private val salt = ByteArray(16)
    private val params = KdfParams(8, 1, 1)
    private val repo by lazy { VaultRepositoryImpl(VaultStorage(file), ::key, disk, { today }) { timesReplaced++ } }

    private fun account(id: String) =
        Account(id = id, type = OtpType.TOTP, label = id, issuer = null, secret = id.padEnd(20).toByteArray())

    /** Opens the file afresh, as after a restart of the phone. */
    private suspend fun savedLabels(): List<String> {
        beforeDiskWork = {}
        val fresh = VaultRepositoryImpl(VaultStorage(file), ::key, disk, { today })
        assertEquals(UnlockResult.UNLOCKED, fresh.unlock(passphrase))
        return fresh.accounts.value.map { it.label }
    }

    @Test fun lockingDuringASaveKeepsTheVaultReadable() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccount(account("first"))
            beforeDiskWork = { repo.lock() }
            repo.addAccount(account("second"))

            assertFalse(repo.isUnlocked.value)
            assertTrue("nothing shows after the lock", repo.accounts.value.isEmpty())
            assertEquals(listOf("first", "second"), savedLabels())
        }

    @Test fun lockingDuringAnUnlockLeavesItLocked() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccount(account("first"))
            repo.lock()
            whileDeriving = { repo.lock() }
            assertEquals(UnlockResult.LOCKED_MEANWHILE, repo.unlock(passphrase))
            assertFalse(repo.isUnlocked.value)
            assertTrue(repo.accounts.value.isEmpty())

            whileDeriving = {}
            assertEquals(UnlockResult.UNLOCKED, repo.unlock(passphrase))
        }

    @Test fun lockingWhileTheVaultIsCreatedLeavesItLockedButThere() =
        runTest {
            whileDeriving = { repo.lock() }
            repo.createVault(passphrase)
            assertFalse(repo.isUnlocked.value)
            whileDeriving = {}
            assertEquals(emptyList<String>(), savedLabels())
        }

    @Test fun keysAreWipedOnceNothingUsesThem() =
        runTest {
            repo.createVault(passphrase)
            repo.lock()
            repo.unlock("wrong".toCharArray())
            repo.unlock(passphrase)
            beforeDiskWork = { repo.lock() }
            repo.addAccount(account("first"))
            whileDeriving = { repo.lock() }
            repo.unlock(passphrase)
            assertEquals(4, keysHandedOut.size)
            keysHandedOut.forEach { key -> assertTrue(key.all { it == 0.toByte() }) }
        }

    @Test fun checkingThePassphraseAgainKeepsTheVaultOpen() =
        runTest {
            repo.createVault(passphrase)
            assertEquals(UnlockResult.WRONG_PASSPHRASE, repo.unlock("wrong".toCharArray()))
            assertTrue(repo.isUnlocked.value)
            assertEquals(UnlockResult.UNLOCKED, repo.unlock(passphrase))
            repo.addAccount(account("first"))
            assertEquals(listOf("first"), savedLabels())
        }

    @Test fun changesOnALockedVaultAreRefused() =
        runTest {
            repo.createVault(passphrase)
            repo.lock()
            val failure = runCatching { repo.addAccount(account("late")) }.exceptionOrNull()
            assertTrue(failure is VaultLockedException)
            assertEquals(emptyList<String>(), savedLabels())
        }

    @Test fun damagedFileIsNotAWrongPassphrase() =
        runTest {
            repo.createVault(passphrase)
            repo.lock()
            file.writeBytes(file.readBytes().copyOf(20))
            assertEquals(UnlockResult.UNREADABLE, repo.unlock(passphrase))
            file.writeText("not a vault at all, but long enough to be one")
            assertEquals(UnlockResult.UNREADABLE, repo.unlock(passphrase))
        }

    @Test fun accountsThatCannotMakeCodesAreNeverWritten() =
        runTest {
            repo.createVault(passphrase)
            listOf(
                account("no key").copy(secret = ByteArray(0)),
                account("digits").copy(digits = 9),
                account("period").copy(period = 0),
            ).forEach { bad ->
                val failure = runCatching { repo.addAccounts(listOf(account("good"), bad)) }.exceptionOrNull()
                assertTrue(bad.id, failure is IllegalArgumentException)
            }
            assertTrue("all or nothing", repo.accounts.value.isEmpty())
        }

    /** One that was renamed here still has its old name in the other app, and makes the same codes. */
    @Test fun importLeavesOutKeysThatAreHereUnderAnyName() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccount(account("a"))
            val count =
                repo.addAccounts(
                    listOf(
                        account("a").copy(id = "renamed", label = "old name", issuer = "Shop"),
                        account("a").copy(id = "other digits", digits = 8),
                        account("b"),
                        account("b").copy(id = "b again"),
                    ),
                )
            assertEquals(2, count.added)
            assertEquals(
                listOf("renamed" to "a", "b again" to "b"),
                count.alreadyThere.map { it.account.id to it.sameAs.id },
            )
            assertEquals(listOf("a", "a", "b"), savedLabels())
        }

    /** Earlier versions saved such accounts. They have to be removable without a crash. */
    @Test fun accountThatCannotMakeCodesCanBeRenamedAndBinned() =
        runTest {
            val broken = account("broken").copy(digits = 9)
            VaultStorage(file).saveAccounts(key(passphrase, salt, params), salt, params, listOf(broken))
            repo.unlock(passphrase)
            repo.updateAccount(broken.copy(label = "renamed"))
            repo.moveToBin("broken")
            assertEquals(listOf("renamed"), repo.bin.value.map { it.label })
        }

    @Test fun counterAtItsLimitStillAnswers() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccount(account("last").copy(type = OtpType.HOTP, counter = OtpRules.COUNTER.last))
            assertEquals(6, repo.advanceHotpCounter("last").length)
        }

    @Test fun restoringForgetsWhatWasKeptForTheOldVault() =
        runTest {
            repo.createVault(passphrase)
            val backup = file.readBytes()
            repo.replaceWithBackup(ByteArray(3))
            assertEquals(0, timesReplaced)
            repo.replaceWithBackup(backup)
            assertEquals(1, timesReplaced)
        }

    @Test fun missingAccountHasNoCode() {
        assertThrows(IllegalArgumentException::class.java) {
            runTest {
                repo.createVault(passphrase)
                repo.advanceHotpCounter("nobody")
            }
        }
    }

    /** The second waits for the first, and the app is left while it waits. */
    @Test fun unlockThatWaitedThroughALockOpensNothing() =
        runTest {
            repo.createVault(passphrase)
            repo.lock()
            var isFirst = true
            Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { io ->
                val slow = VaultRepositoryImpl(VaultStorage(file), ::key, io)
                whileDeriving = {
                    if (isFirst) slow.lock()
                    isFirst = false
                }
                val both = listOf(async { slow.unlock(passphrase) }, async { slow.unlock(passphrase) }).awaitAll()
                assertEquals(List(2) { UnlockResult.LOCKED_MEANWHILE }, both)
                assertFalse(slow.isUnlocked.value)
            }
        }

    /** Going back cancels the save. What reached the disk must not be undone by the next save. */
    @Test fun savedAccountSurvivesACancelledSave() =
        runTest {
            repo.createVault(passphrase)
            lateinit var saving: Job
            beforeDiskWork = { saving.cancel() }
            saving = launch(start = CoroutineStart.LAZY) { repo.addAccount(account("cancelled")) }
            saving.join()
            beforeDiskWork = {}
            repo.addAccount(account("next"))
            assertEquals(listOf("cancelled", "next"), savedLabels())
        }

    @Test fun keyThatCannotBeWorkedOutIsAnAnswer() =
        runTest {
            repo.createVault(passphrase)
            repo.lock()
            whileDeriving = { throw OutOfMemoryError() }
            assertEquals(UnlockResult.FAILED, repo.unlock(passphrase))
            whileDeriving = {}
            assertEquals(UnlockResult.UNLOCKED, repo.unlock(passphrase))
        }

    /** The header is outside the encryption, so its settings can be anything after damage. */
    @Test fun damagedKeySettingsAreADamagedFileAndAskForNoMemory() =
        runTest {
            repo.createVault(passphrase)
            repo.lock()
            val vault = VaultFormat.decode(file.readBytes())
            val tried = keysHandedOut.size
            val damaged =
                listOf(
                    KdfParams(Int.MAX_VALUE, 3, 4),
                    KdfParams(0, 3, 4),
                    KdfParams(65_536, 0, 4),
                    KdfParams(65_536, 3, 0),
                )
            for (params in damaged) {
                file.writeBytes(VaultFormat.encode(vault.header.copy(params = params), vault.ciphertext))
                assertEquals("$params", UnlockResult.UNREADABLE, repo.unlock(passphrase))
            }
            assertEquals(tried, keysHandedOut.size)
        }

    private suspend fun openOn(day: Long) {
        today = day
        repo.lock()
        assertEquals(UnlockResult.UNLOCKED, repo.unlock(passphrase))
    }

    /** The bin is part of the vault, so it is still there after a restart. */
    @Test fun binnedAccountCanComeBackFor30DaysOfUse() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccounts(listOf(account("kept"), account("binned")))
            repo.moveToBin("binned")
            assertEquals(listOf("kept"), repo.accounts.value.map { it.id })
            assertEquals(listOf("kept"), savedLabels())

            val start = today
            for (day in 1..30L) repeat(2) { openOn(start + day) }
            repo.restoreFromBin("binned")
            assertTrue(repo.bin.value.isEmpty())
            assertEquals(listOf("kept", "binned"), savedLabels())
        }

    @Test fun afterThatItIsGoneFromTheFileToo() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccounts(listOf(account("kept"), account("binned")))
            repo.moveToBin("binned")
            val start = today
            for (day in 1..31L) openOn(start + day)
            assertTrue(repo.bin.value.isEmpty())
            openOn(start)
            assertTrue(repo.bin.value.isEmpty())
            assertEquals(listOf("kept"), savedLabels())
        }

    /** The backup may be years old, and is restored to get the binned account back. */
    @Test fun oldBackupStillHasWhatWasInItsBin() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccount(account("binned"))
            repo.moveToBin("binned")
            val backup = file.readBytes()
            repo.deleteAccount("binned")

            today += 1000
            repo.replaceWithBackup(backup)
            openOn(today)
            assertEquals(listOf("binned"), repo.bin.value.map { it.id })
        }

    @Test fun wrongClockDoesNotEmptyTheBin() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccount(account("binned"))
            val right = today
            today = 0
            repo.moveToBin("binned")
            openOn(right)
            openOn(right + 5000)
            openOn(right)
            assertEquals(listOf("binned"), repo.bin.value.map { it.id })
        }

    @Test fun addingABinnedAccountAgainTakesItOutOfTheBin() =
        runTest {
            val counted =
                account("counted").copy(
                    type = OtpType.HOTP,
                    counter = 5,
                    icon = AccountIcon.Letters,
                    group = "Work",
                )
            repo.createVault(passphrase)
            repo.addAccount(counted)
            repo.moveToBin("counted")
            assertEquals(1, repo.addAccounts(listOf(account("counted").copy(id = "again", type = OtpType.HOTP))).added)
            assertTrue(repo.bin.value.isEmpty())
            val back = repo.accounts.value.single()
            assertEquals(5L, back.counter)
            assertEquals(AccountIcon.Letters, back.icon)
            assertEquals("Work", back.group)
        }

    @Test fun backupTakesTheVaultsPlaceAndAsksForItsPassphrase() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccount(account("in the backup"))
            val backup = file.readBytes()
            repo.addAccount(account("later"))

            assertTrue(repo.replaceWithBackup(backup))
            assertFalse(repo.isUnlocked.value)
            assertTrue(repo.awaitsBackupPassphrase.value)
            assertEquals(UnlockResult.UNLOCKED, repo.unlock(passphrase))
            assertFalse(repo.awaitsBackupPassphrase.value)
            assertEquals(listOf("in the backup"), repo.accounts.value.map { it.label })
        }

    @Test fun otherFileReplacesNothing() =
        runTest {
            repo.createVault(passphrase)
            repo.addAccount(account("kept"))
            assertFalse(repo.replaceWithBackup("not a vault".toByteArray()))
            assertTrue(repo.isUnlocked.value)
            assertEquals(listOf("kept"), savedLabels())
        }

    /** A site refuses codes from a counter it has passed. */
    @Test fun importKeepsTheHigherCounterOfAnAccountThatIsAlreadyThere() =
        runTest {
            val counted =
                account("counted").copy(
                    type = OtpType.HOTP,
                    counter = 5,
                    icon = AccountIcon.Letters,
                    group = "Work",
                )
            repo.createVault(passphrase)
            repo.addAccount(counted)
            for (counter in listOf(9L, 7L)) {
                assertEquals(0, repo.addAccounts(listOf(counted.copy(id = "x", counter = counter))).added)
                assertEquals(
                    9L,
                    repo.accounts.value
                        .single()
                        .counter,
                )
            }
        }
}
