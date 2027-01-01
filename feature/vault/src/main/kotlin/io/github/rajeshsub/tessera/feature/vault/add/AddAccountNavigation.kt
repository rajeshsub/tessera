package io.github.rajeshsub.tessera.feature.vault.add

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import io.github.rajeshsub.tessera.feature.vault.icons.ChooseIconScreen
import io.github.rajeshsub.tessera.feature.vault.navigation.AddAccount
import io.github.rajeshsub.tessera.feature.vault.navigation.CheckAccount
import io.github.rajeshsub.tessera.feature.vault.navigation.ChooseNewIcon
import io.github.rajeshsub.tessera.feature.vault.navigation.ImportReportRoute
import io.github.rajeshsub.tessera.feature.vault.navigation.QrScan
import io.github.rajeshsub.tessera.feature.vault.navigation.TypeKey

/**
 * The scanner, the two forms, the icons and the import report. All use the view model that belongs
 * to [AddAccount] as a whole, so what the scanner reads lands in the form a person sees.
 */
internal fun NavGraphBuilder.addAccountDestinations(
    navController: NavHostController,
    viewModel: @Composable (ViewModelStoreOwner) -> AddAccountViewModel,
    camera: CameraSlot? = null,
) {
    val shared: @Composable (NavBackStackEntry) -> AddAccountViewModel = { screen ->
        viewModel(remember(screen) { navController.getBackStackEntry<AddAccount>() })
    }
    // By name: a screen on its way out may ask twice, and must not take the next one with it.
    val leave: () -> Unit = { navController.popBackStack<AddAccount>(inclusive = true) }
    val chooseIcon = { navController.navigate(ChooseNewIcon) { launchSingleTop = true } }

    navigation<AddAccount>(startDestination = QrScan) {
        composable<QrScan> {
            QrScanScreen(
                onCancel = leave,
                onFormFilled = { navController.navigate(CheckAccount) { launchSingleTop = true } },
                onImported = {
                    navController.navigate(ImportReportRoute) {
                        popUpTo<QrScan> { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onTypeKey = { navController.navigate(TypeKey) { launchSingleTop = true } },
                viewModel = shared(it),
                camera = camera,
            )
        }
        composable<CheckAccount> {
            val form = shared(it)
            // Android ended the app in between. The key is kept in memory only, so it has to be scanned again.
            LaunchedEffect(Unit) {
                val key = form.form.value.key
                if (key.isEmpty()) navController.popBackStack<CheckAccount>(inclusive = true)
            }
            CheckAccountScreen(leave, leave, chooseIcon, form)
        }
        composable<TypeKey> { TypeKeyScreen(leave, leave, chooseIcon, shared(it)) }
        composable<ChooseNewIcon> {
            val form = shared(it)
            val shown by form.form.collectAsState()
            val close: () -> Unit = { navController.popBackStack<ChooseNewIcon>(inclusive = true) }
            ChooseIconScreen(
                shown.service.ifBlank { shown.account },
                shown.icon,
                form.ownPicture,
                form::changeIcon,
                close,
            )
        }
        composable<ImportReportRoute> {
            val scan by shared(it).scan.collectAsState()
            val done = scan as? ScanState.Imported
            // As above. The accounts themselves were saved before the report was shown.
            LaunchedEffect(Unit) { if (done == null) leave() }
            if (done != null) ImportReportScreen(done.report, leave)
        }
    }
}
