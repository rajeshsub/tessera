package io.github.rajeshsub.tessera

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.rajeshsub.tessera.data.vault.VaultRepository
import io.github.rajeshsub.tessera.feature.vault.TesseraNavGraph
import io.github.rajeshsub.tessera.feature.vault.icons.BrandIcons
import io.github.rajeshsub.tessera.feature.vault.icons.LocalBrandIcons
import io.github.rajeshsub.tessera.feature.vault.theme.TesseraTheme
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var vaultRepository: VaultRepository

    @Inject lateinit var brandIcons: BrandIcons

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Navigation opens the screen that a launch names, and any app on the phone can launch this one.
        intent.replaceExtras(null as Bundle?)
        intent.data = null
        enableEdgeToEdge()
        lifecycleScope.launch { brandIcons.prepare() }
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        setContent {
            TesseraTheme {
                val isUnlocked by vaultRepository.isUnlocked.collectAsState()
                CompositionLocalProvider(LocalBrandIcons provides brandIcons) {
                    TesseraNavGraph(isUnlocked = isUnlocked, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Turning the phone also stops the activity, but nobody has left the app.
        if (!isChangingConfigurations) vaultRepository.lock()
    }
}
