package io.github.rajeshsub.tessera.feature.vault.add

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.feature.vault.fake.FakeCodeClipboard
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import io.github.rajeshsub.tessera.feature.vault.navigation.AccountList
import io.github.rajeshsub.tessera.feature.vault.navigation.AddAccount
import io.github.rajeshsub.tessera.feature.vault.navigation.CheckAccount
import io.github.rajeshsub.tessera.feature.vault.navigation.ChooseNewIcon
import io.github.rajeshsub.tessera.feature.vault.navigation.ImportReportRoute
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * The real screens and navigation, with the camera replaced by [scan]. Checks what a person sees,
 * because a form filled where nobody looks was the fault.
 */
@Config(qualifiers = "w412dp-h915dp")
@RunWith(RobolectricTestRunner::class)
class ScanToFormTest {
    @get:Rule val compose = createComposeRule()

    private val repo = FakeVaultRepository()
    private var onText: ((String) -> Unit)? = null
    private lateinit var navController: NavHostController

    private fun scan(text: String) {
        compose.waitForIdle()
        compose.runOnUiThread { checkNotNull(onText) { "The camera isn't on screen" }(text) }
        compose.waitForIdle()
    }

    private fun assertListAlone() {
        compose.onNodeWithText("The list").assertIsDisplayed()
        compose.runOnUiThread { assertNull(navController.previousBackStackEntry) }
    }

    @Before fun openScanner() {
        runBlocking { repo.unlock(charArrayOf('p')) }
        compose.setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = AccountList) {
                composable<AccountList> {
                    Button(onClick = { navController.navigate(AddAccount) }) { Text("The list") }
                }
                addAccountDestinations(
                    navController,
                    viewModel = { owner -> viewModel(owner) { AddAccountViewModel(repo, FakeCodeClipboard()) } },
                    camera = { onText = it.onText },
                )
            }
        }
        compose.onNodeWithText("The list").performClick()
    }

    @Test fun scannedAccountShowsWithItsCodeAndIsSaved() {
        scan("otpauth://totp/alice@example.org?secret=JBSWY3DPEHPK3PXP&issuer=Example")
        compose.onNodeWithText("Check and save").assertIsDisplayed()
        compose.onNodeWithText("Example").assertIsDisplayed()
        compose.onNodeWithText("alice@example.org").assertIsDisplayed()
        compose.onNodeWithContentDescription("seconds left", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Save account").performClick()
        assertListAlone()
        assertEquals(
            "alice@example.org",
            repo.accounts.value
                .single()
                .label,
        )
    }

    /** The form is still on screen for a moment after the first press. */
    @Test fun doublePressOnSaveAddsOneAccountAndStopsAtTheList() {
        scan("otpauth://totp/alice@example.org?secret=JBSWY3DPEHPK3PXP")
        compose.mainClock.autoAdvance = false
        repeat(2) {
            compose.onNodeWithText("Save account").performTouchInput { click() }
            repeat(9) {
                compose.mainClock.advanceTimeByFrame()
                ShadowLooper.idleMainLooper()
            }
        }
        compose.mainClock.autoAdvance = true
        assertListAlone()
        assertEquals(1, repo.accounts.value.size)
    }

    @Test fun otherCodeSaysSoAndScanningGoesOn() {
        scan("https://example.org/menu")
        compose.onNodeWithText("This QR code isn't for an account").assertIsDisplayed()
        scan("otpauth://totp/alice@example.org?secret=JBSWY3DPEHPK3PXP")
        compose.onNodeWithText("alice@example.org").assertIsDisplayed()
    }

    @Test fun exportAsksForTheNextPartThenReportsAndReturnsToTheList() {
        scan(AddAccountViewModelTest.PART_1_OF_2)
        compose.onNodeWithText("Part 1 of 2 is in. Now show part 2.").assertIsDisplayed()
        scan(AddAccountViewModelTest.PART_2_OF_2)
        compose.onNodeWithText("2 of 2 accounts are in").assertIsDisplayed()
        compose.onNodeWithText("Show the codes").performClick()
        assertListAlone()
    }

    @Test fun keyCanBeTypedInstead() {
        compose.onNodeWithText("Type a key").performClick()
        compose.onNode(hasText("Service") and hasSetTextAction()).performTextInput("Example")
        compose.onNode(hasText("Key") and hasSetTextAction()).performTextInput("jbsw y3dp ehpk 3pxp")
        compose.onNodeWithText("Save account").performClick()
        assertListAlone()
        assertEquals(
            "Example",
            repo.accounts.value
                .single()
                .issuer,
        )
    }

    @Test fun typingInsteadAfterAScanDoesNotShowTheScannedKey() {
        scan("otpauth://totp/alice@example.org?secret=JBSWY3DPEHPK3PXP")
        compose.runOnUiThread { navController.popBackStack() }
        compose.onNodeWithText("Type a key").performClick()
        compose.onNodeWithText("JBSWY3DPEHPK3PXP").assertDoesNotExist()
        compose.onNodeWithText("alice@example.org").assertDoesNotExist()
    }

    /** After Android has ended the app, the screens come back and what was in memory doesn't. */
    @Test fun screensWithNothingToShowGoBack() {
        compose.waitForIdle()
        compose.runOnUiThread { navController.navigate(CheckAccount) }
        compose.onNodeWithText("Scan a QR code").assertIsDisplayed()
        compose.onNodeWithText("Check and save").assertDoesNotExist()
        compose.runOnUiThread { navController.navigate(ImportReportRoute) }
        assertListAlone()
    }

    @Test fun iconChosenOnItsOwnScreenIsSavedWithTheAccount() {
        scan("otpauth://totp/Stake:alice?secret=JBSWY3DPEHPK3PXP")
        compose.runOnUiThread { navController.navigate(ChooseNewIcon) }
        compose.onNodeWithText("Letters").performClick()
        compose.onNodeWithText("Save account").performClick()
        assertListAlone()
        assertEquals(
            AccountIcon.Letters,
            repo.accounts.value
                .single()
                .icon,
        )
    }
}
