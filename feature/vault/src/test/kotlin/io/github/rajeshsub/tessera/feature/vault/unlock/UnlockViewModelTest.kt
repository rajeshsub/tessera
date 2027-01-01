package io.github.rajeshsub.tessera.feature.vault.unlock

import io.github.rajeshsub.tessera.data.vault.PassphraseDue
import io.github.rajeshsub.tessera.data.vault.UnlockResult
import io.github.rajeshsub.tessera.feature.vault.fake.FakeBiometricKeystore
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import io.github.rajeshsub.tessera.feature.vault.fake.passphraseDue
import io.github.rajeshsub.tessera.feature.vault.unlock.UnlockViewModel.Way
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class UnlockViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repo: FakeVaultRepository

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo = FakeVaultRepository()
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun makeVm(
        keystore: FakeBiometricKeystore = FakeBiometricKeystore(),
        due: PassphraseDue = passphraseDue(),
    ) = UnlockViewModel(repo, keystore, due, dispatcher)

    @Test fun initialStateIsIdle() =
        runTest {
            val vm = makeVm()
            assertEquals(UnlockViewModel.State.Idle, vm.state.value)
        }

    @Test fun vaultExistsFalseByDefault() =
        runTest {
            assertFalse(makeVm().exists.value)
        }

    @Test fun createVaultTransitionsToUnlocked() =
        runTest {
            val vm = makeVm()
            vm.createVault(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(UnlockViewModel.State.Unlocked, vm.state.value)
        }

    @Test fun unlockSuccessTransitionsToUnlocked() =
        runTest {
            repo.setExists(true)
            repo.unlockShouldSucceed = true
            val vm = makeVm()
            vm.unlock(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(UnlockViewModel.State.Unlocked, vm.state.value)
        }

    @Test fun unlockFailureTransitionsToError() =
        runTest {
            repo.setExists(true)
            repo.unlockShouldSucceed = false
            val vm = makeVm()
            vm.unlock(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            assertTrue(vm.state.value is UnlockViewModel.State.Error)
        }

    @Test fun damagedFileIsNotCalledAWrongPassphrase() =
        runTest {
            repo.unlockShouldSucceed = false
            repo.unlockFailure = UnlockResult.UNREADABLE
            val vm = makeVm()
            vm.unlock(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(UnlockViewModel.State.Damaged, vm.state.value)
        }

    @Test fun lockedWhileUnlockingAsksAgain() =
        runTest {
            repo.unlockShouldSucceed = false
            repo.unlockFailure = UnlockResult.LOCKED_MEANWHILE
            val vm = makeVm()
            vm.unlock(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(UnlockViewModel.State.Idle, vm.state.value)
        }

    /** A second Done on the keyboard would otherwise queue an unlock that runs after the app is left. */
    @Test fun secondPressWhileBusyDoesNothing() =
        runTest {
            repo.hold = CompletableDeferred()
            val vm = makeVm()
            vm.unlock(charArrayOf('p'))
            vm.unlock(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(1, repo.unlockCalls.size)
            repo.hold?.complete(Unit)
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(UnlockViewModel.State.Unlocked, vm.state.value)
        }

    @Test fun vaultThatCannotBeWrittenIsAMessage() =
        runTest {
            repo.changeFailure = IOException("No space left")
            val vm = makeVm()
            vm.createVault(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(
                UnlockViewModel.State.Error("The vault couldn't be created. Is the phone full?"),
                vm.state.value,
            )
        }

    @Test fun clearErrorResetsToIdle() =
        runTest {
            repo.setExists(true)
            repo.unlockShouldSucceed = false
            val vm = makeVm()
            vm.unlock(charArrayOf('p'))
            dispatcher.scheduler.advanceUntilIdle()
            vm.clearError()
            assertEquals(UnlockViewModel.State.Idle, vm.state.value)
        }

    @Test fun fingerprintIsAskedForOnlyWhileItIsEnough() {
        assertEquals(Way.PASSPHRASE, makeVm().way.value)
        assertEquals(Way.FINGERPRINT, makeVm(FakeBiometricKeystore(enrolled = true)).way.value)
        val due = makeVm(FakeBiometricKeystore(enrolled = true), passphraseDue(isDue = true))
        assertEquals(Way.PASSPHRASE_IS_DUE, due.way.value)
    }

    @Test fun onlyTypingThePassphraseMakesTheFingerprintEnoughAgain() {
        val due = passphraseDue(isDue = true)
        val keystore = FakeBiometricKeystore(enrolled = true)
        val vm = makeVm(keystore, due)
        vm.unlockWithBiometric(keystore.getDecryptCipher())
        dispatcher.scheduler.advanceUntilIdle()
        assertTrue(due.isDue)
        repo.unlockShouldSucceed = false
        vm.unlock(charArrayOf('p'))
        dispatcher.scheduler.advanceUntilIdle()
        assertTrue(due.isDue)
        repo.unlockShouldSucceed = true
        vm.unlock(charArrayOf('p'))
        dispatcher.scheduler.advanceUntilIdle()
        assertFalse(due.isDue)
    }

    /** Android throws the key away when a fingerprint is added. The button used to do nothing. */
    @Test fun fingerprintWithoutItsKeyLeadsToThePassphrase() {
        val keystore = FakeBiometricKeystore(enrolled = true, hasKey = false)
        val vm = makeVm(keystore)
        assertNull(vm.getBiometricDecryptCipher())
        assertEquals(Way.FINGERPRINT_IS_LOST, vm.way.value)
        assertFalse(keystore.isEnrolled())
    }

    @Test fun fingerprintThatKeepsAnotherPassphraseIsGivenUp() {
        repo.unlockShouldSucceed = false
        val keystore = FakeBiometricKeystore(enrolled = true)
        val vm = makeVm(keystore)
        vm.unlockWithBiometric(keystore.getDecryptCipher())
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(Way.FINGERPRINT_IS_LOST, vm.way.value)
        assertEquals(UnlockViewModel.State.Idle, vm.state.value)
        assertFalse(keystore.isEnrolled())
    }
}
