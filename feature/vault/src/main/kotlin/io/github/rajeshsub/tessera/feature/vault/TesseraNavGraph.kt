package io.github.rajeshsub.tessera.feature.vault

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.rajeshsub.tessera.feature.vault.add.addAccountDestinations
import io.github.rajeshsub.tessera.feature.vault.backup.BackupRestoreScreen
import io.github.rajeshsub.tessera.feature.vault.edit.EditAccountScreen
import io.github.rajeshsub.tessera.feature.vault.export.ExportWarningScreen
import io.github.rajeshsub.tessera.feature.vault.list.AccountListScreen
import io.github.rajeshsub.tessera.feature.vault.navigation.AccountList
import io.github.rajeshsub.tessera.feature.vault.navigation.AddAccount
import io.github.rajeshsub.tessera.feature.vault.navigation.BackupRestore
import io.github.rajeshsub.tessera.feature.vault.navigation.EditAccount
import io.github.rajeshsub.tessera.feature.vault.navigation.ExportWarning
import io.github.rajeshsub.tessera.feature.vault.navigation.Settings
import io.github.rajeshsub.tessera.feature.vault.navigation.Unlock
import io.github.rajeshsub.tessera.feature.vault.settings.SettingsScreen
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
                    onNavigateToAdd = { navController.navigate(AddAccount()) },
                    onNavigateToEdit = { id -> navController.navigate(EditAccount(id)) },
                    onNavigateToSettings = { navController.navigate(Settings) },
                )
            }
            addAccountDestinations(navController, viewModel = { hiltViewModel(it) })
            composable<EditAccount> {
                EditAccountScreen(onBack = { navController.popBackStack<EditAccount>(inclusive = true) })
            }
            composable<Settings> {
                SettingsScreen(
                    onBack = { navController.popBackStack<Settings>(inclusive = true) },
                    onExport = { navController.navigate(ExportWarning) },
                    onBackupRestore = { navController.navigate(BackupRestore) },
                )
            }
            composable<ExportWarning> {
                ExportWarningScreen(onBack = { navController.popBackStack<ExportWarning>(inclusive = true) })
            }
            composable<BackupRestore> {
                BackupRestoreScreen(onBack = { navController.popBackStack<BackupRestore>(inclusive = true) })
            }
        }
    }
}

private const val FADE_MS = 200
