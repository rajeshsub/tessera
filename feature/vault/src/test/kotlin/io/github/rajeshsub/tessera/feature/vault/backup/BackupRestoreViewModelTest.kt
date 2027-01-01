package io.github.rajeshsub.tessera.feature.vault.backup

import io.github.rajeshsub.tessera.data.vault.SafBackupManager
import io.github.rajeshsub.tessera.feature.vault.fake.FakePrefsRepository
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class BackupRestoreViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeVaultRepository()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun makeVm() =
        BackupRestoreViewModel(SafBackupManager(File("unused")), repo, FakePrefsRepository(), dispatcher)

    private fun settle() = dispatcher.scheduler.advanceUntilIdle()

    /** Choosing the file leaves the app, so the vault is locked when the file comes back. */
    @Test fun chosenBackupReplacesNothingBeforeTheYes() =
        runTest {
            val vm = makeVm()
            vm.chooseBackup { byteArrayOf(1, 2, 3).inputStream() }
            settle()
            assertFalse(vm.asksToRestore.first())

            repo.unlock(charArrayOf('p'))
            settle()
            assertTrue(vm.asksToRestore.first())
            assertTrue(repo.restored.isEmpty())

            vm.confirmRestore()
            vm.confirmRestore()
            settle()
            assertArrayEquals(byteArrayOf(1, 2, 3), repo.restored.single())
            assertFalse(repo.isUnlocked.value)
        }

    @Test fun cancellingLeavesTheVaultAlone() =
        runTest {
            repo.unlock(charArrayOf('p'))
            val vm = makeVm()
            vm.chooseBackup { byteArrayOf(1).inputStream() }
            settle()
            vm.cancelRestore()
            vm.confirmRestore()
            settle()
            assertTrue(repo.restored.isEmpty())
            assertTrue(repo.isUnlocked.value)
        }

    /** A cloud drive without a connection throws, and some storage apps answer nothing. */
    @Test fun backupThatCannotBeWrittenIsAMessage() =
        runTest {
            repo.unlock(charArrayOf('p'))
            val files: List<() -> OutputStream?> = listOf({ null }, { throw FileNotFoundException() })
            for (file in files) {
                val vm = makeVm()
                vm.backup(file)
                settle()
                assertEquals(
                    BackupRestoreViewModel.UiEffect.Error("No backup was saved. Is the place you chose online?"),
                    vm.effects.first(),
                )
            }
        }

    private suspend fun messageFor(content: ByteArray?): BackupRestoreViewModel.UiEffect {
        repo.unlock(charArrayOf('p'))
        val vm = makeVm()
        vm.chooseBackup { content?.inputStream() }
        settle()
        vm.confirmRestore()
        settle()
        return vm.effects.first()
    }

    @Test fun otherFileIsAMessage() =
        runTest {
            assertEquals(
                BackupRestoreViewModel.UiEffect.Error("That file isn't a Tessera backup. Nothing was changed."),
                messageFor(ByteArray(0)),
            )
        }

    @Test fun missingOrHugeFileIsAMessage() =
        runTest {
            val unreadable = BackupRestoreViewModel.UiEffect.Error("That file can't be read")
            assertEquals(unreadable, messageFor(null))
            assertEquals(unreadable, messageFor(ByteArray(16 * 1024 * 1024 + 1)))
        }

    @Test fun fullPhoneIsAMessage() =
        runTest {
            repo.changeFailure = IOException("No space left")
            assertEquals(
                BackupRestoreViewModel.UiEffect.Error(
                    "The phone couldn't save the backup. Nothing was changed. Is it full?",
                ),
                messageFor(byteArrayOf(1)),
            )
        }
}
