package io.github.rajeshsub.tessera.feature.vault.add

import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.data.vault.AlreadyThere
import io.github.rajeshsub.tessera.data.vault.RefusedEntry
import io.github.rajeshsub.tessera.data.vault.RefusedReason
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.feature.vault.fake.FakeCodeClipboard
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import io.github.rajeshsub.tessera.feature.vault.icons.OwnPicture
import io.github.rajeshsub.tessera.feature.vault.ui.CodeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AddAccountViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeVaultRepository()
    private val clipboard = FakeCodeClipboard()

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        runTest { repo.unlock(charArrayOf('p')) }
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun settle() = dispatcher.scheduler.advanceUntilIdle()

    /** A form that can be saved, after [change]. */
    private fun save(change: AddAccountViewModel.() -> Unit = {}): AddAccountViewModel {
        val viewModel = AddAccountViewModel(repo, clipboard)
        viewModel.changeService("Example")
        viewModel.changeKey("jbsw y3dp-ehpk 3pxp")
        viewModel.change()
        viewModel.save()
        settle()
        return viewModel
    }

    private fun AddAccountViewModel.looking() = scan.value as ScanState.Looking

    @Test fun typedAccountIsSavedWithAllThatWasChosen() {
        val viewModel =
            save {
                changeAccount(" alice ")
                changeGroup("Work")
                changeIcon(AccountIcon.Letters)
                changeSettings(CodeSettings(OtpType.HOTP, digits = 8, counter = 3))
            }
        assertTrue(viewModel.isSaved.value)
        val saved = repo.accounts.value.single()
        assertEquals(listOf("Example", "alice", "Work"), listOf(saved.issuer, saved.label, saved.group))
        assertEquals(AccountIcon.Letters, saved.icon)
        assertEquals(Triple(OtpType.HOTP, 8, 3L), Triple(saved.type, saved.digits, saved.counter))
    }

    @Test fun oneNameIsEnough() {
        assertTrue(
            save {
                changeService("")
                changeAccount("alice")
            }.isSaved.value,
        )
        assertEquals("Type the name of the service.", save { changeService(" ") }.errors.value.service)
    }

    @Test fun mistakeInTheKeySaysWhichBlock() {
        assertEquals(
            "A key never has a 1 in it. Check the third block of four. Nothing is saved yet.",
            save { changeKey("JBSW Y3DP 1HPK 3PXP") }.errors.value.key,
        )
        assertEquals(
            "A key never has a 0 in it. Check the first block of four. Nothing is saved yet.",
            save { changeKey("jb0w") }.errors.value.key,
        )
        assertEquals("Type the key.", save { changeKey(" - ") }.errors.value.key)
        assertTrue(repo.accounts.value.isEmpty())
    }

    @Test fun settingsThatCannotMakeCodesAreRefused() {
        val settings =
            listOf(CodeSettings(digits = 9), CodeSettings(period = 0), CodeSettings(OtpType.HOTP, counter = -1))
        assertEquals(
            listOf(
                "A code has 6, 7 or 8 digits.",
                "A code lasts from 1 to 86400 seconds.",
                "The counter can't be below 0 or above 1000000000000000.",
            ),
            settings.map { save { changeSettings(it) }.errors.value.settings },
        )
        assertTrue(repo.accounts.value.isEmpty())
    }

    @Test fun errorGoesWhenItsFieldIsChanged() {
        val viewModel = save { changeKey("1") }
        viewModel.changeKey("J")
        assertNull(viewModel.errors.value.key)
    }

    @Test fun pressingSaveTwiceSavesOnce() {
        save { save() }.save()
        settle()
        assertEquals(1, repo.accounts.value.size)
    }

    @Test fun accountThatIsHereAlreadyIsNotAddedAgain() {
        save()
        assertEquals("This key is in Tessera already, as Example.", save().errors.value.save)
        assertEquals(1, repo.accounts.value.size)
    }

    @Test fun whatStopsASaveIsSaidAndTheFormStays() {
        repo.changeFailure = VaultLockedException()
        val viewModel = save()
        assertEquals("Tessera locked first. Press Save account again.", viewModel.errors.value.save)
        assertEquals("Example", viewModel.form.value.service)
        repo.changeFailure = IOException("No space left")
        assertEquals("The phone couldn't save the account. Is it full?", save().errors.value.save)
        repo.changeFailure = null
        viewModel.save()
        settle()
        assertTrue(viewModel.isSaved.value)
    }

    @Test fun scannedAccountFillsTheForm() {
        val viewModel = AddAccountViewModel(repo, clipboard)
        viewModel.onScanned("otpauth://totp/Example:alice?secret=JBSWY3DPEHPK3PXP&digits=8&period=60")
        assertEquals(ScanState.FormFilled, viewModel.scan.value)
        val form = viewModel.form.value
        assertEquals(listOf("Example", "alice", "JBSWY3DPEHPK3PXP"), listOf(form.service, form.account, form.key))
        assertEquals("Time-based, 8 digits, every 60 seconds", form.settings.summary)
    }

    /** Any app that comes to the front can read the clipboard. */
    @Test fun pastedKeyLeavesTheClipboardOnceSaved() {
        save { changeKey("JBSWY3DPEHPK3PXP") }
        assertTrue(clipboard.forgotten.isEmpty())
        repo.changeFailure = IOException("No space left")
        val viewModel = save { pasteKey(" GEZDGNBVGY3TQOJQ ") }
        assertTrue(clipboard.forgotten.isEmpty())
        repo.changeFailure = null
        viewModel.save()
        settle()
        assertEquals(listOf(" GEZDGNBVGY3TQOJQ "), clipboard.forgotten)
    }

    @Test fun typingAfterAScanStartsEmptyAndKeepsWhatWasTyped() {
        val viewModel = AddAccountViewModel(repo, clipboard)
        viewModel.onScanned("otpauth://totp/Example:alice?secret=JBSWY3DPEHPK3PXP")
        viewModel.startTyping()
        assertEquals(AddForm(), viewModel.form.value)
        viewModel.changeService("Typed")
        viewModel.startTyping()
        assertEquals("Typed", viewModel.form.value.service)
    }

    @Test fun codeForSomethingElseIsExplainedAndScanningGoesOn() {
        val viewModel = AddAccountViewModel(repo, clipboard)
        viewModel.onScanned("https://example.org")
        assertEquals("This QR code isn't for an account", viewModel.looking().title)
        assertTrue(viewModel.looking().isProblem)
        viewModel.onScanned("otpauth://totp/alice?secret=JBSWY3DPEHPK3PXP")
        assertEquals(ScanState.FormFilled, viewModel.scan.value)
    }

    @Test fun pictureWithoutACodeIsExplained() {
        val viewModel = AddAccountViewModel(repo, clipboard)
        viewModel.onPicture { null }
        settle()
        assertEquals("There is no QR code in that picture", viewModel.looking().title)
    }

    @Test fun exportIsSavedOnceAllItsPartsAreIn() {
        val viewModel = AddAccountViewModel(repo, clipboard)
        viewModel.onScanned(PART_1_OF_2)
        settle()
        assertEquals("Part 1 of 2 is in. Now show part 2.", viewModel.looking().title)
        assertEquals(listOf(1) to 2, viewModel.looking().run { partsIn to parts })
        assertTrue(repo.accounts.value.isEmpty())

        viewModel.onScanned(PART_2_OF_2)
        settle()
        assertEquals(listOf("one", "two"), repo.accounts.value.map { it.label })
        assertEquals(2, (viewModel.scan.value as ScanState.Imported).report.added)
    }

    /** Choosing a picture leaves the app, which locks it. The export must not be lost, nor saved into nothing. */
    @Test fun exportFromAPictureWaitsUntilTheVaultIsOpen() =
        runTest {
            repo.lock()
            val viewModel = AddAccountViewModel(repo, clipboard)
            viewModel.onPicture { PART_1_OF_2 }
            settle()
            viewModel.onPicture { PART_2_OF_2 }
            settle()
            assertTrue(repo.accounts.value.isEmpty())
            repo.unlock(charArrayOf('p'))
            settle()
            assertEquals(2, repo.accounts.value.size)
        }

    @Test fun exportThatCannotBeSavedSaysSo() {
        repo.changeFailure = VaultLockedException()
        val viewModel = AddAccountViewModel(repo, clipboard)
        viewModel.onScanned(PART_1_OF_2)
        viewModel.onScanned(PART_2_OF_2)
        settle()
        assertEquals("Tessera locked first, so nothing was added", viewModel.looking().title)
    }

    @Test fun reportAccountsForEveryEntry() {
        save { changeAccount("alice") }
        val there = repo.accounts.value
        val renamed = there.single().copy(issuer = "Old name")
        val same = there + renamed
        val report =
            ImportReport(
                3,
                same.map { AlreadyThere(it, there.single()) },
                listOf(RefusedEntry("old", RefusedReason.NO_KEY)),
            )
        assertEquals(6, report.total)
        assertEquals(
            listOf(
                "Example, alice" to "It is here already, with the same key.",
                "Old name, alice" to "It is here already as Example, alice, with the same key.",
                "old" to "Its key is empty in the other app, so it can't make codes.",
            ),
            report.leftOut,
        )
    }

    @Test fun ownPictureBecomesTheIconAndAnUnreadableOneDoesNot() {
        val viewModel = AddAccountViewModel(repo, clipboard)
        viewModel.ownPicture.choose { null }
        settle()
        assertEquals(OwnPicture.State.UNREADABLE, viewModel.ownPicture.state.value)
        assertEquals(AccountIcon.Automatic, viewModel.form.value.icon)
        val picture = AccountIcon.Picture(byteArrayOf(1))
        viewModel.ownPicture.choose { picture }
        settle()
        assertEquals(OwnPicture.State.CHOSEN, viewModel.ownPicture.state.value)
        assertEquals(picture, viewModel.form.value.icon)
    }

    internal companion object {
        // An export of two accounts, "one" and "two", in two parts
        const val PART_1_OF_2 =
            "otpauth-migration://offline?data=ChMKBkhlbGxvIRIDb25lIAEoATACEAEYAiAAKAc%3D"
        const val PART_2_OF_2 =
            "otpauth-migration://offline?data=ChMKBkhlbGxvIRIDdHdvIAEoATACEAEYAiABKAc%3D"
    }
}
