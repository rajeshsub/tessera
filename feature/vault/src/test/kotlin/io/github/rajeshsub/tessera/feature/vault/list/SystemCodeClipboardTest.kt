package io.github.rajeshsub.tessera.feature.vault.list

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** On Android 15, since older ones have no "sensitive" mark. */
@Config(sdk = [35])
@RunWith(RobolectricTestRunner::class)
class SystemCodeClipboardTest {
    private val context = RuntimeEnvironment.getApplication()
    private val system = context.getSystemService(ClipboardManager::class.java)
    private val clipboard = SystemCodeClipboard(context)

    private fun passSeconds(seconds: Long) = ShadowLooper.idleMainLooper(seconds, TimeUnit.SECONDS)

    private fun text() =
        system.primaryClip
            ?.getItemAt(0)
            ?.text
            ?.toString()

    @Test fun codeIsHiddenFromPreviewsAndGoesOnTime() {
        clipboard.copy("123456", clearAfterMs = 30_000)
        assertTrue(system.primaryClipDescription!!.extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
        passSeconds(29)
        assertEquals("123456", text())
        passSeconds(2)
        assertFalse(system.hasPrimaryClip())
    }

    @Test fun secondCodeKeepsItsFullTime() {
        clipboard.copy("111111", clearAfterMs = 30_000)
        passSeconds(20)
        clipboard.copy("222222", clearAfterMs = 30_000)
        passSeconds(20)
        assertEquals("222222", text())
        passSeconds(11)
        assertFalse(system.hasPrimaryClip())
    }

    @Test fun pastedKeyIsForgottenAndNothingElseIs() {
        system.setPrimaryClip(ClipData.newPlainText("key", " JBSW Y3DP "))
        clipboard.forget("other")
        assertEquals(" JBSW Y3DP ", text())
        clipboard.forget(" JBSW Y3DP ")
        assertFalse(system.hasPrimaryClip())
    }

    @Test fun somethingElseCopiedSinceIsLeftAlone() {
        clipboard.copy("123456", clearAfterMs = 30_000)
        system.setPrimaryClip(ClipData.newPlainText("address", "1 Example Street"))
        passSeconds(31)
        assertEquals("1 Example Street", text())
    }
}
