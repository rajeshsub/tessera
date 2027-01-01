package io.github.rajeshsub.tessera.feature.vault.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import io.github.rajeshsub.tessera.feature.vault.R
import io.github.rajeshsub.tessera.feature.vault.ui.Ask
import io.github.rajeshsub.tessera.feature.vault.ui.ButtonKind
import io.github.rajeshsub.tessera.feature.vault.ui.MainTab
import io.github.rajeshsub.tessera.feature.vault.ui.TabScreen
import io.github.rajeshsub.tessera.feature.vault.ui.WideButton

@Composable
fun BackupRestoreScreen(
    onOpenTab: (MainTab) -> Unit,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val asksToRestore by viewModel.asksToRestore.collectAsState(initial = false)

    val backupLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream"),
        ) { uri ->
            if (uri != null) viewModel.backup { context.contentResolver.openToReplace(uri) }
        }

    val restoreLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.chooseBackup { context.contentResolver.openInputStream(uri) }
            }
        }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is BackupRestoreViewModel.UiEffect.BackupDone ->
                    snackbar.showSnackbar("Backup complete")
                is BackupRestoreViewModel.UiEffect.Error -> snackbar.showSnackbar(effect.message)
            }
        }
    }

    if (asksToRestore) {
        Ask("Replace this vault with the backup?", "Replace", viewModel::confirmRestore, viewModel::cancelRestore) {
            Text(
                "Accounts that are only in this vault are lost. " +
                    "You unlock the backup with the passphrase it was made with.",
            )
        }
    }

    TabScreen(MainTab.BACKUP, onOpenTab, snackbar) {
        Text("Save a backup", style = MaterialTheme.typography.titleLarge)
        Text(
            "A locked copy of all your accounts. Only your passphrase opens it, so any place will do.",
            Modifier.padding(top = 6.dp, bottom = 12.dp),
        )
        WideButton("Save backup", { backupLauncher.launch("tessera_backup.vault") }, icon = R.drawable.ic_backup)
        Text("Restore a backup", Modifier.padding(top = 32.dp), style = MaterialTheme.typography.titleLarge)
        Text(
            "It takes the place of the accounts that are here now. " +
                "You unlock it with the passphrase it was made with.",
            Modifier.padding(top = 6.dp, bottom = 12.dp),
        )
        WideButton("Choose a backup", { restoreLauncher.launch(arrayOf("*/*")) }, kind = ButtonKind.SECOND)
    }
}
