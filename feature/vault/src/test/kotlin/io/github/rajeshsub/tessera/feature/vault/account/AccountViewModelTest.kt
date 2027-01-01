package io.github.rajeshsub.tessera.feature.vault.account

import androidx.lifecycle.SavedStateHandle
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.core.model.OtpProblem
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.data.vault.VaultLockedException
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import io.github.rajeshsub.tessera.feature.vault.ui.CodeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeVaultRepository()

    // As an earlier version saved it, with the service in the name as well.
    private val account =
        Account("a", OtpType.TOTP, "Example:alice", "Example", "Hello!".toByteArray(), group = "Work")

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        runTest { repo.unlock(charArrayOf('p')) }
        repo.seed(listOf(account, account.copy(id = "b", group = "Home")))
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun settle() = dispatcher.scheduler.advanceUntilIdle()

    private fun makeVm() = AccountViewModel(SavedStateHandle(mapOf("accountId" to "a")), repo).also { settle() }

    private fun saved() = repo.accounts.value.first { it.id == "a" }

    @Test fun eachChangeIsSavedAndTheKeyIsKept() {
        val viewModel = makeVm()
        viewModel.changeAccountName("bob")
        viewModel.changeService("Another")
        viewModel.changeGroup(null)
        viewModel.changeIcon(AccountIcon.Letters)
        viewModel.changeSettings(CodeSettings(OtpType.HOTP, counter = 4))
        settle()
        assertEquals(listOf("Another", "bob", null), listOf(saved().issuer, saved().label, saved().group))
        assertEquals(AccountIcon.Letters, saved().icon)
        assertEquals(OtpType.HOTP to 4L, saved().type to saved().counter)
        assertArrayEquals(account.secret, saved().secret)
        assertEquals(
            "the other account stays as it is",
            "Home",
            repo.accounts.value
                .last()
                .group,
        )
    }

    @Test fun newServiceTakesTheOldOneOutOfTheName() {
        makeVm().changeService("Another")
        settle()
        assertEquals("alice", saved().label)
    }

    @Test fun oneNameHasToStay() {
        val viewModel = makeVm()
        assertNull(viewModel.problemWithService(""))
        viewModel.changeService("")
        settle()
        assertNull(saved().issuer)
        assertNotNull(viewModel.problemWithAccountName(""))
    }

    @Test fun settingsThatCannotMakeCodesAreAProblem() {
        assertEquals(OtpProblem.DIGITS, makeVm().problemWith(CodeSettings(digits = 12)))
    }

    @Test fun groupsAreOfferedInOrder() = assertEquals(listOf("Home", "Work"), makeVm().groups.value)

    /** Choosing a picture leaves the app, which locks it. */
    @Test fun changeMadeWhileLockedIsSavedAfterUnlocking() =
        runTest {
            val viewModel = makeVm()
            repo.lock()
            viewModel.ownPicture.choose { AccountIcon.Picture(byteArrayOf(1)) }
            settle()
            repo.seed(listOf(account))
            repo.unlock(charArrayOf('p'))
            settle()
            assertEquals(AccountIcon.Picture(byteArrayOf(1)), saved().icon)
        }

    @Test fun movingToTheBinHappensOnce() {
        val viewModel = makeVm()
        viewModel.moveToBin()
        viewModel.moveToBin()
        settle()
        assertTrue(viewModel.isInBin.value)
        assertEquals(1, repo.bin.value.size)
    }

    @Test fun changeThatFailsIsAMessageAndThePageStays() {
        val viewModel = makeVm()
        repo.changeFailure = VaultLockedException()
        viewModel.moveToBin()
        settle()
        assertFalse(viewModel.isInBin.value)
        assertEquals("Tessera locked first. Nothing was changed.", viewModel.error.value)
    }
}
