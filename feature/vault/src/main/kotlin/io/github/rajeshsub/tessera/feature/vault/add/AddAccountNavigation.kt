package io.github.rajeshsub.tessera.feature.vault.add

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStoreOwner
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.github.rajeshsub.tessera.feature.vault.navigation.AccountList
import io.github.rajeshsub.tessera.feature.vault.navigation.AddAccount
import io.github.rajeshsub.tessera.feature.vault.navigation.QrScan

/**
 * The form and the scanner. Both use the view model that belongs to the form, so what the scanner
 * reads lands in the form a person sees.
 */
internal fun NavGraphBuilder.addAccountDestinations(
    navController: NavHostController,
    viewModel: @Composable (ViewModelStoreOwner) -> AddAccountViewModel,
    camera: CameraSlot? = null,
) {
    composable<AddAccount> { form ->
        AddAccountScreen(
            // By name: a screen on its way out may ask twice, and must not take the next one with it.
            onBack = { navController.popBackStack<AddAccount>(inclusive = true) },
            onQrScan = { navController.navigate(QrScan) { launchSingleTop = true } },
            viewModel = viewModel(form),
        )
    }
    composable<QrScan> { scanner ->
        val form = remember(scanner) { navController.getBackStackEntry<AddAccount>() }
        val shared = viewModel(form)
        val onBack: () -> Unit = { navController.popBackStack<QrScan>(inclusive = true) }
        val onImported: () -> Unit = { navController.popBackStack<AccountList>(inclusive = false) }
        if (camera == null) {
            QrScanScreen(onBack, onFormFilled = onBack, onImported, shared)
        } else {
            QrScanScreen(onBack, onFormFilled = onBack, onImported, shared, camera)
        }
    }
}
