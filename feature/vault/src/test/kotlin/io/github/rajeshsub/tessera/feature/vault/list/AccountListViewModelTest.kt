package io.github.rajeshsub.tessera.feature.vault.list

import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.feature.vault.fake.FakeCodeClipboard
import io.github.rajeshsub.tessera.feature.vault.fake.FakePrefsRepository
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AccountListViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val repo = FakeVaultRepository()
    private val prefs = FakePrefsRepository()
    private val clipboard = FakeCodeClipboard()

    private fun account(
        id: String,
        service: String = "Example",
        group: String? = null,
        type: OtpType = OtpType.TOTP,
    ) = Account(id, type, "$id@example.org", service, ByteArray(20) { 7 }, group = group)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    /** Runs [test] with the screen showing, so that the codes are kept up to date. */
    private fun showing(
        vararg accounts: Account,
        test: suspend (AccountListViewModel) -> Unit,
    ) = scope.runTest {
        repo.unlock(charArrayOf('p'))
        repo.seed(accounts.toList())
        val viewModel = AccountListViewModel(repo, prefs, clipboard)
        val screen = launch { viewModel.state.collect {} }
        settle()
        test(viewModel)
        screen.cancel()
    }

    private fun settle() = scope.testScheduler.runCurrent()

    private fun AccountListViewModel.ids() = state.value.rows.map { it.account.id }

    @Test fun lockedIsNotTheSameAsEmpty() =
        showing { viewModel ->
            assertTrue(viewModel.state.value.isReady)
            repo.lock()
            settle()
            assertFalse(viewModel.state.value.isReady)
        }

    @Test fun codeIsCopiedAndGivenItsTimeToGo() =
        showing(account("a")) { viewModel ->
            val row =
                viewModel.state.value.rows
                    .single()
            assertEquals(6, row.code.length)
            assertTrue(row.secondsLeft in 1..30)
            viewModel.copyCode(row)
            settle()
            val seconds = prefs.clipboardTimeoutSeconds.first()
            assertEquals(listOf(row.code to seconds * 1_000L), clipboard.copies)
            assertEquals("Example code copied. It clears in $seconds seconds.", viewModel.message.value?.text)
            assertTrue(
                viewModel.state.value.rows
                    .single()
                    .isCopied,
            )
            scope.testScheduler.advanceTimeBy(4_001)
            assertNull(viewModel.message.value)
        }

    @Test fun groupsShowTheirAccountsAndCounts() =
        showing(account("a", group = "work"), account("b", group = "Home"), account("c")) { viewModel ->
            val tabs = listOf(GroupTab(null, 3), GroupTab("Home", 1), GroupTab("work", 1))
            assertEquals(tabs, viewModel.state.value.groups)
            viewModel.openGroup("work")
            settle()
            assertEquals(listOf("a"), viewModel.ids())
        }

    @Test fun groupThatIsGoneShowsAllAgain() =
        showing(account("a", group = "Work"), account("b")) { viewModel ->
            viewModel.openGroup("Work")
            repo.seed(listOf(account("a"), account("b")))
            settle()
            assertEquals(listOf("a", "b"), viewModel.ids())
            assertTrue(
                viewModel.state.value.groups
                    .isEmpty(),
            )
        }

    @Test fun searchLooksInBothNamesAndInEveryGroup() =
        showing(account("alice", "Café", "Home"), account("bob", "GitHub", "Work")) { viewModel ->
            viewModel.openGroup("Work")
            for ((typed, found) in mapOf("cafe" to "alice", "BOB" to "bob", "bob git" to "bob")) {
                viewModel.search(typed)
                settle()
                assertEquals(typed, listOf(found), viewModel.ids())
            }
            viewModel.search("nobody")
            settle()
            assertTrue(viewModel.ids().isEmpty())
            viewModel.stopSearch()
            settle()
            assertEquals(listOf("bob"), viewModel.ids())
        }

    @Test fun countingAccountShowsACodeOnlyWhenAsked() =
        showing(account("a", type = OtpType.HOTP)) { viewModel ->
            fun row() =
                viewModel.state.value.rows
                    .single()
            assertEquals("", row().code)
            viewModel.copyCode(row())
            settle()
            val first = row().code
            assertEquals(first, clipboard.copies.single().first)
            // Pressing the code again copies it. Only the button makes a new one.
            viewModel.copyCode(row())
            settle()
            assertEquals(1L, row().account.counter)
            viewModel.newCode(row().account)
            settle()
            assertNotEquals(first, row().code)
            assertEquals(2L, row().account.counter)
        }

    @Test fun doublePressUsesUpOneCode() =
        showing(account("a", type = OtpType.HOTP)) { viewModel ->
            val row =
                viewModel.state.value.rows
                    .single()
            viewModel.copyCode(row)
            viewModel.copyCode(row)
            settle()
            assertEquals(1, clipboard.copies.size)
            assertEquals(
                1L,
                viewModel.state.value.rows
                    .single()
                    .account.counter,
            )
        }

    @Test fun lockingForgetsWhatWasShown() =
        showing(account("a", group = "Work", type = OtpType.HOTP)) { viewModel ->
            viewModel.newCode(
                viewModel.state.value.rows
                    .single()
                    .account,
            )
            settle()
            viewModel.search("a")
            repo.lock()
            settle()
            repo.seed(listOf(account("a", type = OtpType.HOTP)))
            repo.unlock(charArrayOf('p'))
            settle()
            assertNull(viewModel.state.value.query)
            assertEquals(
                "",
                viewModel.state.value.rows
                    .single()
                    .code,
            )
        }

    @Test fun badEntriesFromAnEarlierVersionShowAsBrokenBesideTheGoodOnes() {
        val good = account("good")
        showing(
            good.copy(id = "no key", secret = ByteArray(0)),
            good.copy(id = "9 digits", digits = 9),
            good.copy(id = "period 0", period = 0),
            good,
        ) { viewModel ->
            val rows = viewModel.state.value.rows
            assertEquals(listOf(true, true, true, false), rows.map { it.isBroken })
            assertEquals(6, rows.last().code.length)
            viewModel.copyCode(rows.first())
            settle()
            assertTrue(clipboard.copies.isEmpty())
        }
    }

    @Test fun binnedAccountCanBeBroughtBack() =
        showing(account("a"), account("b")) { viewModel ->
            repo.moveToBin("a")
            settle()
            assertEquals(CodesMessage("Example is in the bin for 30 days.", "a"), viewModel.message.value)
            viewModel.undo()
            settle()
            assertNull(viewModel.message.value)
            assertEquals(setOf("a", "b"), viewModel.ids().toSet())
        }

    /** Those that were there before have been announced once. */
    @Test fun unlockingAnnouncesNothing() =
        showing(account("a")) { viewModel ->
            repo.moveToBin("a")
            settle()
            scope.testScheduler.advanceTimeBy(10_001)
            repo.lock()
            settle()
            repo.unlock(charArrayOf('p'))
            settle()
            assertNull(viewModel.message.value)
        }

    @Test fun fullPhoneIsAMessageAndNoCodeIsCopied() =
        showing(account("a", type = OtpType.HOTP)) { viewModel ->
            repo.changeFailure = IOException("No space left")
            viewModel.newCode(
                viewModel.state.value.rows
                    .single()
                    .account,
            )
            settle()
            assertTrue(clipboard.copies.isEmpty())
            assertEquals(
                "No code was made, because the phone couldn't save. Is it full?",
                viewModel.message.value?.text,
            )
        }
}
