package io.github.rajeshsub.tessera.feature.vault.add

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import io.github.rajeshsub.tessera.feature.vault.navigation.AccountList
import io.github.rajeshsub.tessera.feature.vault.navigation.AddAccount
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/**
 * The real form, scanner and navigation, with the camera replaced by [scan]. Checks what a person
 * sees, because a form filled where nobody looks was the fault.
 */
@RunWith(RobolectricTestRunner::class)
class ScanToFormTest {
    @get:Rule val compose = createComposeRule()

    private val repo = FakeVaultRepository()
    private var onText: ((String) -> Unit)? = null

    private fun scan(text: String) {
        compose.waitForIdle()
        compose.runOnUiThread { checkNotNull(onText) { "The camera isn't on screen" }(text) }
        compose.waitForIdle()
    }

    @Before fun openScanner() {
        compose.setContent {
            val navController = rememberNavController()
            NavHost(navController, startDestination = AccountList) {
                composable<AccountList> {
                    Button(onClick = { navController.navigate(AddAccount()) }) { Text("The list") }
                }
                addAccountDestinations(
                    navController,
                    viewModel = { owner -> viewModel(owner) { AddAccountViewModel(repo) } },
                    camera = { onText = it },
                )
            }
        }
        compose.onNodeWithText("The list").performClick()
        compose.onNodeWithContentDescription("Scan QR").performClick()
    }

    @Test fun scannedAccountShowsInTheFormAndIsSaved() {
        scan("otpauth://totp/alice@example.org?secret=JBSWY3DPEHPK3PXP&issuer=Example")
        compose.onNodeWithText("Add Account").assertIsDisplayed()
        compose.onNodeWithText("alice@example.org").assertIsDisplayed()
        compose.onNodeWithText("JBSWY3DPEHPK3PXP").assertIsDisplayed()

        compose.onNodeWithText("Save").performScrollTo().performClick()
        compose.onNodeWithText("The list").assertIsDisplayed()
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
        compose.onNodeWithText("Save").performScrollTo()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        repeat(2) {
            compose.onNodeWithText("Save").performTouchInput { click() }
            repeat(9) {
                compose.mainClock.advanceTimeByFrame()
                ShadowLooper.idleMainLooper()
            }
        }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("The list").assertIsDisplayed()
        assertEquals(1, repo.accounts.value.size)
    }

    @Test fun otherCodeSaysSoAndScanningGoesOn() {
        scan("https://example.org/menu")
        compose.onNodeWithText("This QR code isn't for an account. Still looking.").assertIsDisplayed()
        scan("otpauth://totp/alice@example.org?secret=JBSWY3DPEHPK3PXP")
        compose.onNodeWithText("alice@example.org").assertIsDisplayed()
    }

    @Test fun exportAsksForTheNextPartThenReportsAndReturnsToTheList() {
        scan(AddAccountViewModelTest.PART_1_OF_2)
        compose
            .onNodeWithText("Part 1 of 2 is in. Now show part 2. Nothing is saved until all are in.")
            .assertIsDisplayed()
        scan(AddAccountViewModelTest.PART_2_OF_2)
        compose.onNodeWithText("2 of 2 accounts added").assertIsDisplayed()
        compose.onNodeWithText("Show accounts").performClick()
        compose.onNodeWithText("The list").assertIsDisplayed()
    }
}
