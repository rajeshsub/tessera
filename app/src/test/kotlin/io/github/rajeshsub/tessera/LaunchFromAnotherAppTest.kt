package io.github.rajeshsub.tessera

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
@RunWith(RobolectricTestRunner::class)
class LaunchFromAnotherAppTest {
    @get:Rule val compose = createEmptyComposeRule()

    /** Any app on the phone can start this one, and could name the screen to open. */
    @Test fun anotherAppCannotChooseTheScreenItOpensOn() {
        val app = RuntimeEnvironment.getApplication()
        val screen = "io.github.rajeshsub.tessera.feature.vault.navigation.ChooseAccountIcon".hashCode()
        val launch =
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("android-support-nav:controller:deepLinkIds", intArrayOf(0, screen))
        ActivityScenario.launch<MainActivity>(launch).use {
            compose.onNodeWithText("Create a passphrase").assertIsDisplayed()
        }
    }
}
