package io.github.rajeshsub.tessera.feature.vault

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.rajeshsub.tessera.core.model.title
import io.github.rajeshsub.tessera.feature.vault.account.AccountScreen
import io.github.rajeshsub.tessera.feature.vault.account.AccountViewModel
import io.github.rajeshsub.tessera.feature.vault.add.addAccountDestinations
import io.github.rajeshsub.tessera.feature.vault.backup.BackupRestoreScreen
import io.github.rajeshsub.tessera.feature.vault.bin.BinScreen
import io.github.rajeshsub.tessera.feature.vault.export.ExportWarningScreen
import io.github.rajeshsub.tessera.feature.vault.icons.ChooseIconScreen
import io.github.rajeshsub.tessera.feature.vault.list.AccountListScreen
import io.github.rajeshsub.tessera.feature.vault.list.CodesExits
import io.github.rajeshsub.tessera.feature.vault.navigation.AccountDetails
import io.github.rajeshsub.tessera.feature.vault.navigation.AccountList
import io.github.rajeshsub.tessera.feature.vault.navigation.AddAccount
import io.github.rajeshsub.tessera.feature.vault.navigation.BackupRestore
import io.github.rajeshsub.tessera.feature.vault.navigation.Bin
import io.github.rajeshsub.tessera.feature.vault.navigation.ChooseAccountIcon
import io.github.rajeshsub.tessera.feature.vault.navigation.ExportWarning
import io.github.rajeshsub.tessera.feature.vault.navigation.Settings
import io.github.rajeshsub.tessera.feature.vault.navigation.TypeKey
import io.github.rajeshsub.tessera.feature.vault.navigation.Unlock
import io.github.rajeshsub.tessera.feature.vault.settings.SettingsScreen
import io.github.rajeshsub.tessera.feature.vault.ui.MainTab
import io.github.rajeshsub.tessera.feature.vault.unlock.UnlockScreen

@Composable
fun TesseraNavGraph(
    isUnlocked: Boolean,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    LockGate(navController, isUnlocked, modifier) {
        NavHost(
            navController = navController,
            startDestination = Unlock,
            enterTransition = { lockAware { fadeIn(tween(FADE_MS)) } ?: EnterTransition.None },
            exitTransition = { lockAware { fadeOut(tween(FADE_MS)) } ?: ExitTransition.None },
            modifier = Modifier.fillMaxSize(),
        ) {
            composable<Unlock> {
                LeaveAppOnBack(navController)
                UnlockScreen(onUnlocked = navController::leaveUnlock)
            }
            composable<AccountList> {
                AccountListScreen(
                    CodesExits(
                        onScan = { navController.navigate(AddAccount) { launchSingleTop = true } },
                        onTypeKey = { navController.navigate(TypeKey) { launchSingleTop = true } },
                        onOpenAccount = { navController.navigate(AccountDetails(it)) { launchSingleTop = true } },
                        onOpenTab = navController::openTab,
                    ),
                )
            }
            addAccountDestinations(navController, viewModel = { hiltViewModel(it) })
            composable<AccountDetails> { page ->
                AccountScreen(
                    onBack = { navController.popBackStack<AccountDetails>(inclusive = true) },
                    onChooseIcon = { navController.navigate(ChooseAccountIcon) { launchSingleTop = true } },
                    viewModel = hiltViewModel(page),
                )
            }
            composable<ChooseAccountIcon> { screen ->
                val page = remember(screen) { navController.getBackStackEntry<AccountDetails>() }
                val viewModel: AccountViewModel = hiltViewModel(page)
                val account by viewModel.account.collectAsState()
                val close: () -> Unit = { navController.popBackStack<ChooseAccountIcon>(inclusive = true) }
                account?.let { ChooseIconScreen(it.title, it.icon, viewModel.ownPicture, viewModel::changeIcon, close) }
            }
            composable<Settings> {
                SettingsScreen(
                    onOpenTab = navController::openTab,
                    onOpenBin = { navController.navigate(Bin) { launchSingleTop = true } },
                    onExport = { navController.navigate(ExportWarning) { launchSingleTop = true } },
                )
            }
            composable<Bin> { BinScreen(onBack = { navController.popBackStack<Bin>(inclusive = true) }) }
            composable<ExportWarning> {
                ExportWarningScreen(onBack = { navController.popBackStack<ExportWarning>(inclusive = true) })
            }
            composable<BackupRestore> {
                BackupRestoreScreen(onOpenTab = navController::openTab)
            }
        }
    }
}

/** Back from any tab leads to the codes. */
private fun NavHostController.openTab(tab: MainTab) {
    val change: NavOptionsBuilder.() -> Unit = {
        popUpTo<AccountList>()
        launchSingleTop = true
    }
    when (tab) {
        MainTab.CODES -> popBackStack<AccountList>(inclusive = false)
        MainTab.BACKUP -> navigate(BackupRestore, change)
        MainTab.SETTINGS -> navigate(Settings, change)
    }
}

private const val FADE_MS = 200
