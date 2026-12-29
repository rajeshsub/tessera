package io.github.rajeshsub.tessera.feature.vault.add

import app.cash.turbine.test
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.data.vault.ImportCount
import io.github.rajeshsub.tessera.data.vault.RefusedEntry
import io.github.rajeshsub.tessera.data.vault.RefusedReason
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddAccountViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repo: FakeVaultRepository

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo = FakeVaultRepository()
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun makeVm() = AddAccountViewModel(repo)

    @Test fun initialFormIsEmpty() {
        val form = makeVm().form.value
        assertEquals("", form.label)
        assertEquals("", form.secret)
    }

    @Test fun updateLabelReflectsInForm() {
        val vm = makeVm()
        vm.updateLabel("Alice")
        assertEquals("Alice", vm.form.value.label)
    }

    @Test fun saveEmitsErrorForEmptyLabel() =
        runTest {
            val vm = makeVm()
            vm.effects.test {
                vm.save()
                dispatcher.scheduler.advanceUntilIdle()
                val effect = awaitItem()
                assertTrue(effect is AddAccountViewModel.UiEffect.Error)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test fun saveEmitsErrorForInvalidSecret() =
        runTest {
            val vm = makeVm()
            vm.updateLabel("Alice")
            vm.updateSecret("NOT_BASE32!!!")
            vm.effects.test {
                vm.save()
                dispatcher.scheduler.advanceUntilIdle()
                val effect = awaitItem()
                assertTrue(effect is AddAccountViewModel.UiEffect.Error)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test fun saveValidAccountEmitsSaved() =
        runTest {
            val vm = makeVm()
            vm.updateLabel("Alice")
            vm.updateSecret("JBSWY3DPEHPK3PXP")
            vm.effects.test {
                vm.save()
                dispatcher.scheduler.advanceUntilIdle()
                assertEquals(AddAccountViewModel.UiEffect.Saved, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test fun saveValidAccountAddsToRepository() =
        runTest {
            val vm = makeVm()
            vm.updateLabel("Alice")
            vm.updateSecret("JBSWY3DPEHPK3PXP")
            vm.save()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(1, repo.accounts.value.size)
            assertEquals("Alice", repo.accounts.value[0].label)
        }

    private val scanned = "otpauth://totp/Example:alice?secret=JBSWY3DPEHPK3PXP&issuer=Example"

    private fun AddAccountViewModel.message() = (scan.value as AddAccountViewModel.ScanState.Looking).message

    private fun save(edit: AddAccountViewModel.() -> Unit): AddAccountViewModel.UiEffect {
        val vm = makeVm()
        vm.updateLabel("Alice")
        vm.updateSecret("JBSWY3DPEHPK3PXP")
        vm.edit()
        lateinit var effect: AddAccountViewModel.UiEffect
        runTest {
            vm.effects.test {
                vm.save()
                dispatcher.scheduler.advanceUntilIdle()
                effect = awaitItem()
            }
        }
        return effect
    }

    @Test fun scannedCodeFillsTheForm() {
        val vm = makeVm()
        vm.onScanned(scanned)
        assertEquals("JBSWY3DPEHPK3PXP", vm.form.value.secret)
        assertEquals("Example:alice", vm.form.value.label)
        assertEquals(AddAccountViewModel.ScanState.FormFilled, vm.scan.value)
    }

    @Test fun codeForSomethingElseSaysSoAndTheNextOneStillWorks() {
        val vm = makeVm()
        vm.onScanned("https://example.org/menu")
        assertEquals("This QR code isn't for an account. Still looking.", vm.message())
        assertEquals("", vm.form.value.secret)
        vm.onScanned(scanned)
        assertEquals("JBSWY3DPEHPK3PXP", vm.form.value.secret)
    }

    @Test fun closingTheScannerClearsItsMessage() {
        val vm = makeVm()
        vm.onScanned("https://example.org/menu")
        vm.scanHandled()
        assertEquals(null, vm.message())
    }

    @Test fun exportInPartsSavesNothingUntilTheLastOne() =
        runTest {
            val vm = makeVm()
            vm.onScanned(PART_1_OF_2)
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals("Part 1 of 2 is in. Now show part 2. Nothing is saved until all are in.", vm.message())
            assertTrue(repo.accounts.value.isEmpty())

            vm.onScanned(PART_2_OF_2)
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(listOf("one", "two"), repo.accounts.value.map { it.label })
            assertEquals("2 of 2 accounts added", (vm.scan.value as AddAccountViewModel.ScanState.Imported).title)
        }

    @Test fun exportThatCannotBeSavedSaysSo() =
        runTest {
            repo.changeFailure = VaultLockedException()
            val vm = makeVm()
            vm.onScanned(PART_1_OF_2)
            vm.onScanned(PART_2_OF_2)
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals("Tessera locked first, so nothing was added. Scan the export again.", vm.message())
        }

    @Test fun importReportAccountsForEveryEntry() {
        val report =
            importedState(ImportCount(added = 3, alreadyThere = 1), listOf(RefusedEntry("old", RefusedReason.NO_KEY)))
        assertEquals("3 of 5 accounts added", report.title)
        assertTrue(report.details.contains("Already in Tessera: 1"))
        assertTrue(report.details.contains("Not added: old, because its key is empty"))
    }

    @Test fun accountsThatCannotMakeCodesAreNotSaved() {
        val refusals =
            listOf(
                save { updateSecret("") },
                save { updateSecret("- -") },
                save { updateDigits(9) },
                save { updatePeriod(0) },
                save {
                    updateType(OtpType.HOTP)
                    updateCounter(-1)
                },
            )
        assertEquals(
            listOf(
                "Enter the secret key",
                "Enter the secret key",
                "Digits must be 6, 7 or 8",
                "Period must be from 1 to 86400 seconds",
                "Counter can't be below 0",
            ),
            refusals.map { (it as AddAccountViewModel.UiEffect.Error).message },
        )
        assertTrue(repo.accounts.value.isEmpty())
    }

    @Test fun lockingBeforeTheSaveIsAMessageAndKeepsTheForm() {
        repo.changeFailure = VaultLockedException()
        assertEquals(AddAccountViewModel.UiEffect.Error("Tessera locked first. Press Save again."), save { })
    }

    @Test fun pressingSaveTwiceSavesOnce() =
        runTest {
            val vm = makeVm()
            vm.updateLabel("Alice")
            vm.updateSecret("JBSWY3DPEHPK3PXP")
            vm.save()
            vm.save()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(1, repo.accounts.value.size)
        }

    internal companion object {
        // An export of two accounts, "one" and "two", in two parts
        const val PART_1_OF_2 =
            "otpauth-migration://offline?data=ChMKBkhlbGxvIRIDb25lIAEoATACEAEYAiAAKAc%3D"
        const val PART_2_OF_2 =
            "otpauth-migration://offline?data=ChMKBkhlbGxvIRIDdHdvIAEoATACEAEYAiABKAc%3D"
    }
}
