package io.github.rajeshsub.tessera.feature.vault

import androidx.activity.ComponentActivity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.rajeshsub.tessera.feature.vault.navigation.AccountList
import io.github.rajeshsub.tessera.feature.vault.navigation.AddAccount
import io.github.rajeshsub.tessera.feature.vault.navigation.Unlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The real gate and back stack, with plain stand-ins for the screens. */
@RunWith(RobolectricTestRunner::class)
class LockGateTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var isUnlocked by mutableStateOf(false)
    private lateinit var navController: NavHostController

    @Before fun show() {
        compose.setContent {
            navController = rememberNavController()
            LockGate(navController, isUnlocked) {
                NavHost(
                    navController,
                    startDestination = Unlock,
                    enterTransition = { lockAware { fadeIn(tween(SLOW_MS)) } ?: EnterTransition.None },
                    exitTransition = { lockAware { fadeOut(tween(SLOW_MS)) } ?: ExitTransition.None },
                ) {
                    composable<Unlock> {
                        LeaveAppOnBack(navController)
                        Button(onClick = {
                            isUnlocked = true
                            navController.leaveUnlock()
                        }) { Text("Unlock") }
                    }
                    composable<AccountList> {
                        Button(onClick = { navController.navigate(AddAccount()) }) { Text("Codes") }
                    }
                    composable<AddAccount> {
                        var typed by rememberSaveable { mutableStateOf("") }
                        TextField(typed, { typed = it })
                    }
                }
            }
        }
    }

    private fun lock() {
        isUnlocked = false
        compose.waitForIdle()
    }

    private fun assertOnlyUnlockShows() {
        compose.onNodeWithText("Unlock").assertIsDisplayed()
        compose.onNodeWithText("Codes").assertDoesNotExist()
    }

    @Test fun startsLockedAndOpensTheCodes() {
        assertOnlyUnlockShows()
        compose.onNodeWithText("Unlock").performClick()
        compose.onNodeWithText("Codes").assertIsDisplayed()
        compose.runOnUiThread { assertNull("Back from the codes leaves the app", navController.previousBackStackEntry) }
    }

    @Test fun lockingBringsTheUnlockScreenBackEveryTime() {
        repeat(3) {
            compose.onNodeWithText("Unlock").performClick()
            compose.onNodeWithText("Codes").assertIsDisplayed()
            lock()
            assertOnlyUnlockShows()
        }
    }

    /** Looks at every frame: the typed key must not show, not even while a screen fades away. */
    @Test fun nothingShowsWhileItLocks() {
        compose.onNodeWithText("Unlock").performClick()
        compose.onNodeWithText("Codes").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("JBSWY3DP")
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { isUnlocked = false }
        compose.waitForIdle()
        repeat(60) { frame ->
            compose.mainClock.advanceTimeByFrame()
            val showsKey = compose.onAllNodesWithText("JBSWY3DP").fetchSemanticsNodes().isNotEmpty()
            val isCovered = compose.onAllNodesWithTag(LOCK_COVER).fetchSemanticsNodes().isNotEmpty()
            assertTrue("The key shows in frame $frame", !showsKey || isCovered)
        }
        compose.onNodeWithText("JBSWY3DP").assertDoesNotExist()
        compose.onNodeWithTag(LOCK_COVER).assertDoesNotExist()
        compose.onNodeWithText("Unlock").assertIsDisplayed()
    }

    @Test fun backOnTheUnlockScreenLeavesTheApp() {
        compose.onNodeWithText("Unlock").performClick()
        lock()
        val unlockScreen = navController.currentBackStackEntry?.id
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertOnlyUnlockShows()
        assertEquals("the same one, never closed", unlockScreen, navController.currentBackStackEntry?.id)
        assertFalse(compose.activity.isFinishing)
    }

    @Test fun halfTypedFormIsStillThereAfterUnlocking() {
        compose.onNodeWithText("Unlock").performClick()
        compose.onNodeWithText("Codes").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("JBSW Y3DP")
        lock()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("Unlock").performClick()
        compose.onNodeWithText("JBSW Y3DP").assertIsDisplayed()
    }

    private companion object {
        const val SLOW_MS = 700
    }
}
