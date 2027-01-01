package io.github.rajeshsub.tessera.feature.vault.export

import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class ExportViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeVaultRepository()
    private val account =
        Account(id = "a", type = OtpType.TOTP, label = "alice", issuer = null, secret = "Hello!".toByteArray())

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun settle() = dispatcher.scheduler.advanceUntilIdle()

    /**
     * Choosing the file leaves the app, so the vault is locked when the file comes back. Whoever
     * unlocks it then has to say yes: a borrowed phone could have been handed back like this.
     */
    @Test fun keysAreWrittenOnlyAfterUnlockingAndAYes() =
        runTest {
            val file = ByteArrayOutputStream()
            var timesOpened = 0
            val vm = ExportViewModel(repo, dispatcher)
            vm.chooseFile {
                timesOpened++
                file
            }
            settle()
            assertFalse(vm.asksToExport.first())

            repo.seed(listOf(account))
            repo.unlock(charArrayOf('p'))
            settle()
            assertTrue(vm.asksToExport.first())
            assertEquals(0, timesOpened)

            vm.confirmExport()
            vm.confirmExport()
            settle()
            assertEquals(1, timesOpened)
            assertTrue(file.toString().startsWith("otpauth://totp/alice?secret="))
            assertEquals(ExportViewModel.UiEffect.ExportDone, vm.effects.first())
        }

    @Test fun cancelledExportWritesNothing() =
        runTest {
            repo.unlock(charArrayOf('p'))
            val vm = ExportViewModel(repo, dispatcher)
            vm.chooseFile { error("opened") }
            vm.cancelExport()
            vm.confirmExport()
            settle()
            assertFalse(vm.asksToExport.first())
        }

    @Test fun fileThatCannotBeOpenedIsAnError() =
        runTest {
            repo.unlock(charArrayOf('p'))
            val files: List<() -> OutputStream?> = listOf({ null }, { throw FileNotFoundException() })
            for (file in files) {
                val vm = ExportViewModel(repo, dispatcher)
                vm.chooseFile(file)
                vm.confirmExport()
                settle()
                assertEquals(
                    ExportViewModel.UiEffect.Error("Nothing was exported. The file can't be written."),
                    vm.effects.first(),
                )
            }
        }
}
