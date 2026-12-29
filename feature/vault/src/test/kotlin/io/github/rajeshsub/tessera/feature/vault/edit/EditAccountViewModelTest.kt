package io.github.rajeshsub.tessera.feature.vault.edit

import androidx.lifecycle.SavedStateHandle
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditAccountViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeVaultRepository()
    private val account =
        Account(id = "a", type = OtpType.TOTP, label = "alice", issuer = "Example", secret = "Hello!".toByteArray())

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun makeVm() = EditAccountViewModel(SavedStateHandle(mapOf("accountId" to "a")), repo)

    @Test fun everyChangeIsSavedAndTheKeyIsKept() =
        runTest {
            repo.seed(listOf(account))
            val vm = makeVm()
            dispatcher.scheduler.advanceUntilIdle()
            vm.updateLabel("bob")
            vm.updateType(OtpType.HOTP)
            vm.updateCounter(4)
            vm.save()
            dispatcher.scheduler.advanceUntilIdle()
            val saved = repo.accounts.value.single()
            assertEquals(Triple("bob", OtpType.HOTP, 4L), Triple(saved.label, saved.type, saved.counter))
            assertArrayEquals(account.secret, saved.secret)
        }

    @Test fun openedWhileLockedItFillsInAfterUnlocking() =
        runTest {
            val vm = makeVm()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals("", vm.form.value.label)
            repo.seed(listOf(account))
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals("alice", vm.form.value.label)
        }

    @Test fun lockingBeforeTheSaveIsAMessage() =
        runTest {
            repo.seed(listOf(account))
            val vm = makeVm()
            dispatcher.scheduler.advanceUntilIdle()
            repo.changeFailure = VaultLockedException()
            vm.save()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(
                EditAccountViewModel.UiEffect.Error("Tessera locked first. Nothing was changed."),
                vm.effects.first(),
            )
        }

    @Test fun nothingElseHappensOnceDeleted() =
        runTest {
            repo.seed(listOf(account))
            val vm = makeVm()
            dispatcher.scheduler.advanceUntilIdle()
            vm.delete()
            vm.save()
            dispatcher.scheduler.advanceUntilIdle()
            vm.save()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(EditAccountViewModel.UiEffect.Deleted, vm.effects.first())
            assertNull(withTimeoutOrNull(1) { vm.effects.first() })
        }

    @Test fun settingsThatCannotMakeCodesAreRefused() =
        runTest {
            repo.seed(listOf(account))
            val vm = makeVm()
            dispatcher.scheduler.advanceUntilIdle()
            vm.updateDigits(12)
            vm.save()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(
                6,
                repo.accounts.value
                    .single()
                    .digits,
            )
        }
}
