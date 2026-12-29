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

@OptIn(ExperimentalCoroutinesApi::class)
class ExportViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeVaultRepository()
    private val account =
        Account(id = "a", type = OtpType.TOTP, label = "alice", issuer = null, secret = "Hello!".toByteArray())

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    /** Choosing the file leaves the app, so the vault is locked when the file comes back. */
    @Test fun fileChosenWhileLockedIsWrittenOnlyAfterUnlocking() =
        runTest {
            val file = ByteArrayOutputStream()
            var opened = false
            ExportViewModel(repo).exportPlaintext {
                opened = true
                file
            }
            dispatcher.scheduler.advanceTimeBy(60_000)
            assertFalse(opened)

            repo.seed(listOf(account))
            repo.unlock(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            assertTrue(file.toString().startsWith("otpauth://totp/alice?secret="))
        }

    /** Plain keys must not be written at an unlock hours after they were asked for. */
    @Test fun exportIsDroppedWhenTesseraStaysLocked() =
        runTest {
            var opened = false
            val vm = ExportViewModel(repo)
            vm.exportPlaintext {
                opened = true
                ByteArrayOutputStream()
            }
            dispatcher.scheduler.advanceTimeBy(5 * 60_000)
            repo.unlock(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            assertFalse(opened)
            assertEquals(
                ExportViewModel.UiEffect.Error("Nothing was exported, because Tessera stayed locked"),
                vm.effects.first(),
            )
        }

    @Test fun fileThatCannotBeOpenedIsAnError() =
        runTest {
            repo.unlock(charArrayOf('p'))
            val vm = ExportViewModel(repo)
            vm.exportPlaintext { null }
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(ExportViewModel.UiEffect.Error("Export failed"), vm.effects.first())
        }
}
