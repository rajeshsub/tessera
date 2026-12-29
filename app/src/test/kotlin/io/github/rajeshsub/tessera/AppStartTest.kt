package io.github.rajeshsub.tessera

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Starts the whole app with its real wiring. Creating a vault needs the phone: Argon2 is native code. */
@RunWith(RobolectricTestRunner::class)
class AppStartTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun firstStartAsksForAPassphrase() {
        compose.onNodeWithText("Set up your vault").assertIsDisplayed()
        compose.onNodeWithText("No accounts yet. Tap + to add one.").assertDoesNotExist()
    }

    @Test fun turningThePhoneKeepsTheUnlockScreen() {
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Set up your vault").assertIsDisplayed()
    }
}
