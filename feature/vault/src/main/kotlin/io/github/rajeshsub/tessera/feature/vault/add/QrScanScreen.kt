package io.github.rajeshsub.tessera.feature.vault.add

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.rajeshsub.tessera.feature.vault.R
import io.github.rajeshsub.tessera.feature.vault.ui.ButtonKind
import io.github.rajeshsub.tessera.feature.vault.ui.Headline
import io.github.rajeshsub.tessera.feature.vault.ui.LineIcon
import io.github.rajeshsub.tessera.feature.vault.ui.ScreenBar
import io.github.rajeshsub.tessera.feature.vault.ui.WideButton

private enum class CameraState { READY, NOT_ALLOWED, NOT_WORKING }

@Composable
internal fun QrScanScreen(
    onCancel: () -> Unit,
    onFormFilled: () -> Unit,
    onImported: () -> Unit,
    onTypeKey: () -> Unit,
    viewModel: AddAccountViewModel,
    /** Null for the phone's own camera, which needs permission. */
    camera: CameraSlot? = null,
) {
    val scan by viewModel.scan.collectAsState()
    val context = LocalContext.current
    var isLightOn by rememberSaveable { mutableStateOf(false) }
    var isBroken by remember { mutableStateOf(false) }
    val isAllowed = camera != null || cameraPermission()

    LaunchedEffect(scan) {
        when (scan) {
            is ScanState.FormFilled -> {
                viewModel.scanHandled()
                onFormFilled()
            }
            is ScanState.Imported -> onImported()
            is ScanState.Looking -> Unit
        }
    }
    val cancel = {
        viewModel.scanHandled()
        onCancel()
    }
    BackHandler(onBack = cancel)
    val pictures =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val resolver = context.contentResolver
            if (uri != null) viewModel.onPicture { resolver.readQrCode(uri) }
        }
    val usePicture = { pictures.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val typeKey = {
        viewModel.scanHandled()
        viewModel.startTyping()
        onTypeKey()
    }
    val state =
        when {
            !isAllowed -> CameraState.NOT_ALLOWED
            isBroken -> CameraState.NOT_WORKING
            else -> CameraState.READY
        }

    Scaffold(
        bottomBar = {
            if (state == CameraState.READY) ScanActions(isLightOn, { isLightOn = !isLightOn }, usePicture, typeKey)
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScreenBar("Scan a QR code", "Cancel", cancel, icon = R.drawable.ic_close)
            if (state == CameraState.READY) {
                val looking = scan as? ScanState.Looking ?: ScanState.Looking()
                CameraAndMessage(looking) {
                    val use = CameraUse(isLightOn, viewModel::onScanned) { isBroken = true }
                    if (camera == null) QrCameraPreview(use, Modifier.fillMaxSize()) else camera(use)
                }
            } else {
                NoCamera(state, { isBroken = false }, usePicture, typeKey)
            }
        }
    }
}

/** Side by side when the phone lies on its side. The message never takes the camera's half. */
@Composable
private fun ColumnScope.CameraAndMessage(
    looking: ScanState.Looking,
    camera: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
    val height = maxHeight
    val view: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.background(Color(0xFF1C1B22)).clipToBounds(), Alignment.Center) {
            camera()
            Aim(looking.isProblem)
        }
    }
    if (maxWidth > height) {
        Row {
            view(Modifier.weight(1f).fillMaxHeight())
            ScanMessage(looking, Modifier.weight(1f).heightIn(max = height))
        }
    } else {
        Column {
            view(Modifier.weight(1f).fillMaxWidth())
            ScanMessage(looking, Modifier.heightIn(min = 132.dp, max = height / 2))
        }
    }
}

/** Asks once when the scanner opens, and looks again when the person comes back from the phone's settings. */
@Composable
private fun cameraPermission(): Boolean {
    val context = LocalContext.current

    fun isGranted() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var isAllowed by remember { mutableStateOf(isGranted()) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed = it }
    LaunchedEffect(Unit) { if (!isAllowed) request.launch(Manifest.permission.CAMERA) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isAllowed = isGranted() }
    return isAllowed
}

/** The four corners to hold the code in. */
@Composable
private fun Aim(isProblem: Boolean) {
    val color = if (isProblem) Color(0xFFFFB3AF) else Color.White
    Canvas(
        Modifier
            .padding(32.dp)
            .sizeIn(maxWidth = 270.dp, maxHeight = 270.dp)
            .aspectRatio(1f)
            .fillMaxSize(),
    ) {
        val arm = 34.dp.toPx()
        val stroke = Stroke(6.dp.toPx(), cap = StrokeCap.Square)
        listOf(0f to 0f, size.width to 0f, 0f to size.height, size.width to size.height).forEach { (x, y) ->
            val inX = if (x == 0f) arm else -arm
            val inY = if (y == 0f) arm else -arm
            val corner =
                Path().apply {
                    moveTo(x + inX, y)
                    lineTo(x, y)
                    lineTo(x, y + inY)
                }
            drawPath(corner, color, style = stroke)
        }
    }
}

@Composable
private fun ScanMessage(
    looking: ScanState.Looking,
    modifier: Modifier,
) {
    val color = if (looking.isProblem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp, 18.dp, 20.dp, 20.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (looking.isProblem) LineIcon(R.drawable.ic_warn, size = 24.dp, tint = color)
            Text(looking.title, color = color, style = MaterialTheme.typography.titleLarge)
        }
        Text(looking.details, style = MaterialTheme.typography.bodyLarge)
        // More than these can't be told apart in a row. The title has the numbers in any case.
        if (looking.parts in 2..5) Parts(looking)
    }
}

@Composable
private fun Parts(looking: ScanState.Looking) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(3.dp)) {
        for (part in 1..looking.parts) {
            val isIn = part in looking.partsIn
            Row(
                Modifier
                    .weight(1f)
                    .background(if (isIn) colors.primary else Color.Transparent)
                    .border(1.5.dp, if (isIn) colors.primary else colors.outline)
                    .heightIn(min = 48.dp),
                Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                Alignment.CenterVertically,
            ) {
                val color = if (isIn) colors.onPrimary else colors.onSurfaceVariant
                Text("Part $part", color = color, style = MaterialTheme.typography.labelLarge)
                if (isIn) LineIcon(R.drawable.ic_check, size = 18.dp, tint = color)
            }
        }
    }
}

@Composable
private fun ScanActions(
    isLightOn: Boolean,
    onLight: () -> Unit,
    onPicture: () -> Unit,
    onTypeKey: () -> Unit,
) {
    val hasLight = LocalContext.current.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.navigationBarsPadding().padding(vertical = 8.dp)) {
            val each = Modifier.weight(1f)
            if (hasLight) {
                val state = if (isLightOn) "On" else "Off"
                ScanAction(
                    if (isLightOn) "Light off" else "Light",
                    R.drawable.ic_light,
                    onLight,
                    each.semantics {
                        stateDescription =
                            state
                    },
                )
            }
            ScanAction("Use a picture", R.drawable.ic_picture, onPicture, each)
            ScanAction("Type a key", R.drawable.ic_key, onTypeKey, each)
        }
    }
}

@Composable
private fun ScanAction(
    text: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = TextButton(onClick, modifier.heightIn(min = 64.dp), shape = MaterialTheme.shapes.small) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        LineIcon(icon)
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
private fun NoCamera(
    state: CameraState,
    onTryAgain: () -> Unit,
    onPicture: () -> Unit,
    onTypeKey: () -> Unit,
) {
    val context = LocalContext.current
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state == CameraState.NOT_ALLOWED) {
            Headline("Tessera can't use the camera")
            Text(
                "Camera access is off for this app. Turn it on to scan, or add the account another way.",
                style = MaterialTheme.typography.bodyLarge,
            )
            WideButton("Open phone settings", {
                val app = Uri.fromParts("package", context.packageName, null)
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
            })
        } else {
            Headline("The camera didn't open")
            Text(
                "Another app may be using it. Close that app, or add the account another way.",
                style = MaterialTheme.typography.bodyLarge,
            )
            WideButton("Try again", onTryAgain)
        }
        WideButton("Use a picture", onPicture, kind = ButtonKind.SECOND, icon = R.drawable.ic_picture)
        WideButton("Type a key", onTypeKey, kind = ButtonKind.SECOND, icon = R.drawable.ic_key)
    }
}
