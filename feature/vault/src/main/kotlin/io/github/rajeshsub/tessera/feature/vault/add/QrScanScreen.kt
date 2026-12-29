package io.github.rajeshsub.tessera.feature.vault.add

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/** Shows the camera, and gives each text it reads to the function it is passed. */
internal typealias CameraSlot = @Composable (onText: (String) -> Unit) -> Unit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QrScanScreen(
    onBack: () -> Unit,
    onFormFilled: () -> Unit,
    onImported: () -> Unit,
    viewModel: AddAccountViewModel,
    camera: CameraSlot = { onText -> PermittedCamera(onText) },
) {
    val scan by viewModel.scan.collectAsState()

    LaunchedEffect(scan) {
        if (scan is AddAccountViewModel.ScanState.FormFilled) {
            viewModel.scanHandled()
            onFormFilled()
        }
    }

    val leave = {
        viewModel.scanHandled()
        onBack()
    }
    BackHandler(onBack = leave)

    (scan as? AddAccountViewModel.ScanState.Imported)?.let { imported ->
        val close = {
            viewModel.scanHandled()
            onImported()
        }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(imported.title) },
            text = { Text(imported.details) },
            confirmButton = { TextButton(onClick = close) { Text("Show accounts") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan QR Code") },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            (scan as? AddAccountViewModel.ScanState.Looking)?.message?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                camera(viewModel::onScanned)
            }
        }
    }
}

@Composable
private fun PermittedCamera(onText: (String) -> Unit) {
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var unavailable by remember { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted -> permissionGranted = granted }

    LaunchedEffect(Unit) {
        if (!permissionGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    when {
        !permissionGranted ->
            CameraMessage(
                "Tessera needs the camera to scan. Allow it in the phone's settings, " +
                    "or go back and type the key.",
            )
        unavailable ->
            CameraMessage(
                "The camera didn't open. Another app may be using it. Go back and try again, or type the key.",
            )
        else ->
            QrCameraPreview(
                onText = onText,
                onUnavailable = { unavailable = true },
                modifier = Modifier.fillMaxSize(),
            )
    }
}

@Composable
private fun CameraMessage(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(24.dp))
}
