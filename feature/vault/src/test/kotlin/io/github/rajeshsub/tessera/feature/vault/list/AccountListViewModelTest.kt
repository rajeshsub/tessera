package io.github.rajeshsub.tessera.feature.vault.list

import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.feature.vault.fake.FakeCodeClipboard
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AccountListViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repo: FakeVaultRepository
    private lateinit var prefs: FakePrefsRepository
    private val clipboard = FakeCodeClipboard()

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo = FakeVaultRepository()
        prefs = FakePrefsRepository()
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun makeVm() =
        AccountListViewModel(
            vaultRepository = repo,
            prefsRepository = prefs,
            clipboard = clipboard,
        )

    @Test fun itemsEmptyOnInit() =
        runTest {
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            assertTrue(vm.items.value.isEmpty())
        }

    @Test fun itemsReflectRepositoryAccounts() =
        runTest {
            repo.seed(listOf(makeTotpAccount("a1")))
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            assertEquals(1, vm.items.value.size)
            assertEquals(
                "a1",
                vm.items.value[0]
                    .account.id,
            )
        }

    @Test fun toggleRevealChangesIsRevealed() =
        runTest {
            repo.seed(listOf(makeTotpAccount("a1")))
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            assertFalse(vm.items.value[0].isRevealed)
            vm.toggleReveal("a1")
            assertTrue(vm.items.value[0].isRevealed)
        }

    @Test fun deleteAccountRemovesFromRepo() =
        runTest {
            repo.seed(listOf(makeTotpAccount("a1"), makeTotpAccount("a2")))
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            vm.deleteAccount("a1")
            dispatcher.scheduler.runCurrent()
            assertEquals(1, repo.accounts.value.size)
            assertEquals("a2", repo.accounts.value[0].id)
        }

    @Test fun lockCallsRepoLock() =
        runTest {
            repo.seed(listOf(makeTotpAccount("a1")))
            repo.unlock(charArrayOf('p'))
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            assertTrue(repo.isUnlocked.value)
            vm.lock()
            assertFalse(repo.isUnlocked.value)
        }

    @Test fun totpItemHasCurrentCode() =
        runTest {
            repo.seed(listOf(makeTotpAccount("a1")))
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            assertTrue(
                vm.items.value[0]
                    .currentCode
                    .isNotEmpty(),
            )
            assertEquals(
                6,
                vm.items.value[0]
                    .currentCode.length,
            )
        }

    @Test fun hotpItemHasEmptyCodeInitially() =
        runTest {
            repo.seed(listOf(makeHotpAccount("h1")))
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            assertEquals("", vm.items.value[0].currentCode)
        }

    @Test fun badEntriesFromAnEarlierVersionShowAsBrokenBesideTheGoodOnes() =
        runTest {
            val good = makeTotpAccount("good")
            repo.seed(
                listOf(
                    good.copy(id = "no key", secret = ByteArray(0)),
                    good.copy(id = "9 digits", digits = 9),
                    good.copy(id = "period 0", period = 0),
                    good,
                ),
            )
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            assertEquals(listOf(true, true, true, false), vm.items.value.map { it.isBroken })
            assertEquals(
                6,
                vm.items.value
                    .last()
                    .currentCode.length,
            )
        }

    @Test fun lockingHidesTheCodesThatWereShown() =
        runTest {
            repo.unlock(charArrayOf('p'))
            repo.seed(listOf(makeTotpAccount("a1")))
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            vm.toggleReveal("a1")
            repo.lock()
            dispatcher.scheduler.runCurrent()
            repo.unlock(charArrayOf('p'))
            repo.seed(listOf(makeTotpAccount("a1")))
            dispatcher.scheduler.runCurrent()
            assertFalse(vm.items.value[0].isRevealed)
        }

    @Test fun copiedCodeIsGivenItsTimeToGo() =
        runTest {
            repo.seed(listOf(makeTotpAccount("a1")))
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            vm.copyCode("a1")
            dispatcher.scheduler.runCurrent()
            val seconds = prefs.clipboardTimeoutSeconds.first()
            assertEquals(
                listOf(
                    vm.items.value
                        .single()
                        .currentCode to seconds * 1_000L,
                ),
                clipboard.copies,
            )
        }

    @Test fun fullPhoneIsAMessageAndNoCodeIsCopied() =
        runTest {
            repo.seed(listOf(makeHotpAccount("h1")))
            repo.changeFailure = IOException("No space left")
            val vm = makeVm()
            dispatcher.scheduler.runCurrent()
            vm.copyCode("h1")
            vm.deleteAccount("h1")
            dispatcher.scheduler.runCurrent()
            assertTrue(clipboard.copies.isEmpty())
            assertEquals(
                AccountListViewModel.UiEffect.ShowSnackbar(
                    "No code was made, because the phone couldn't save. Is it full?",
                ),
                vm.effects.first(),
            )
        }

    private fun makeTotpAccount(id: String) =
        Account(
            id = id,
            type = OtpType.TOTP,
            label = "label-$id",
            issuer = "Issuer",
            secret = ByteArray(20) { it.toByte() },
        )

    private fun makeHotpAccount(id: String) =
        Account(
            id = id,
            type = OtpType.HOTP,
            label = "hotp-$id",
            issuer = null,
            secret = ByteArray(20) { it.toByte() },
            counter = 0L,
        )
}
