package io.github.rajeshsub.tessera.feature.vault.export

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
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
import io.github.rajeshsub.tessera.feature.vault.backup.openToReplace
import io.github.rajeshsub.tessera.feature.vault.ui.Ask
import io.github.rajeshsub.tessera.feature.vault.ui.ButtonKind
import io.github.rajeshsub.tessera.feature.vault.ui.Note
import io.github.rajeshsub.tessera.feature.vault.ui.NoteKind
import io.github.rajeshsub.tessera.feature.vault.ui.ScreenBar
import io.github.rajeshsub.tessera.feature.vault.ui.WideButton

@Composable
fun ExportWarningScreen(
    onBack: () -> Unit,
    viewModel: ExportViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    val exportLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/plain"),
        ) { uri ->
            if (uri != null) {
                viewModel.chooseFile { context.contentResolver.openToReplace(uri) }
            }
        }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ExportViewModel.UiEffect.ExportDone -> {
                    snackbar.showSnackbar("Export complete")
                    onBack()
                }
                is ExportViewModel.UiEffect.Error -> snackbar.showSnackbar(effect.message)
            }
        }
    }

    val asksToExport by viewModel.asksToExport.collectAsState(initial = false)
    if (asksToExport) {
        Ask("Export every key now?", "Export", viewModel::confirmExport, viewModel::cancelExport) {
            Text("The file you chose will hold them as plain text. If you didn't choose one, press Cancel.")
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScreenBar("Export without a lock", "Settings", onBack)
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 18.dp, 20.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Note(NoteKind.WARNING) {
                    Text(
                        "Anyone who opens this file can make your codes.",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "It holds every key as plain text. Use it only to move to another app, then delete it.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                WideButton("Export the keys", { exportLauncher.launch("tessera_export.txt") }, kind = ButtonKind.DANGER)
                WideButton("Cancel", onBack, kind = ButtonKind.QUIET)
            }
        }
    }
}
