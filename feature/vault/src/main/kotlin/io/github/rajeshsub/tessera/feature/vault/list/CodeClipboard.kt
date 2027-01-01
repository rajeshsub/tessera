package io.github.rajeshsub.tessera.feature.vault.list

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

interface CodeClipboard {
    /** Copies [code], and takes it off the clipboard after [clearAfterMs]. */
    fun copy(
        code: String,
        clearAfterMs: Long,
    )

    /** Takes [text] off the clipboard, unless something else was copied since. */
    fun forget(text: String)
}

/** Clears in the app's own scope, because the screen that copied is gone once the app is locked. */
@Singleton
class SystemCodeClipboard
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : CodeClipboard {
        private val clipboard = context.getSystemService(ClipboardManager::class.java)
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private var clearing: Job? = null

        override fun copy(
            code: String,
            clearAfterMs: Long,
        ) {
            val clip = ClipData.newPlainText(LABEL, code)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                clip.description.extras =
                    PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
            }
            clipboard.setPrimaryClip(clip)
            clearing?.cancel()
            clearing =
                scope.launch {
                    delay(clearAfterMs)
                    clear()
                }
        }

        override fun forget(text: String) {
            val copied = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
            if (copied?.text?.toString() == text) clipboard.clearPrimaryClip()
        }

        // Android shows the clipboard's label only to the app in front. In front, something copied
        // since then is left alone. Behind another app there is no telling, so the code goes.
        private fun clear() {
            val label = clipboard.primaryClipDescription?.label
            if (label == null || label == LABEL) clipboard.clearPrimaryClip()
        }

        private companion object {
            const val LABEL = "Tessera code"
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal interface CodeClipboardModule {
    @Binds
    fun clipboard(clipboard: SystemCodeClipboard): CodeClipboard
}
