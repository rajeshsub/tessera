package io.github.rajeshsub.tessera

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Starts the whole app with its real wiring. Creating a vault needs the phone: Argon2 is native code. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
@RunWith(RobolectricTestRunner::class)
class AppStartTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun firstStartAsksForAPassphrase() {
        compose.onNodeWithText("Create a passphrase").assertIsDisplayed()
        compose.onNodeWithText("Add your first account").assertDoesNotExist()
    }

    @Test fun turningThePhoneKeepsTheUnlockScreen() {
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Create a passphrase").assertIsDisplayed()
    }
}
