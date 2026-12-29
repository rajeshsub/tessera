package io.github.rajeshsub.tessera.feature.vault.add

import android.content.Context
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.Executors

/** The camera picture, with every new QR code it sees given to [onText]. It keeps looking until it is removed. */
@Composable
internal fun QrCameraPreview(
    onText: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val currentOnText by rememberUpdatedState(onText)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)

    DisposableEffect(owner) {
        val camera = QrCamera(context, owner, previewView, { currentOnText(it) }, { currentOnUnavailable() })
        camera.start()
        onDispose { camera.stop() }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}

private class QrCamera(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val previewView: PreviewView,
    private val onText: (String) -> Unit,
    private val onUnavailable: () -> Unit,
) {
    private val mainThread = ContextCompat.getMainExecutor(context)
    private val analysisThread = Executors.newSingleThreadExecutor()
    private val decoder = QrFrameDecoder()
    private var provider: ProcessCameraProvider? = null
    private var useCases = emptyList<UseCase>()
    private var stopped = false

    // Only the analysis thread uses it. A code is reported once, not on every frame it is in.
    private var lastText: String? = null

    fun start() {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({ if (!stopped) bind { future.get() } }, mainThread)
    }

    fun stop() {
        stopped = true
        // Only its own: a scanner opened again meanwhile has bound others.
        useCases.forEach { provider?.unbind(it) }
        analysisThread.shutdown()
    }

    private fun bind(cameraProvider: () -> ProcessCameraProvider) {
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val analysis =
            ImageAnalysis
                .Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(DETAILED)
                .build()
                .also { it.setAnalyzer(analysisThread, ::analyze) }
        try {
            provider =
                cameraProvider().also {
                    it.unbindAll()
                    it.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            useCases = listOf(preview, analysis)
        } catch (
            // No camera, a camera that is in use and a driver that fails all arrive as different exceptions.
            @Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception,
        ) {
            onUnavailable()
        }
    }

    private fun analyze(frame: ImageProxy) =
        frame.use {
            val plane = it.planes[0]
            val bytes = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
            val text = decoder.decode(bytes, plane.rowStride, it.width, it.height)
            if (text != null && text != lastText) {
                lastText = text
                mainThread.execute { if (!stopped) onText(text) }
            }
        }

    private companion object {
        // The default 640x480 is too coarse for the dense codes of an export.
        val DETAILED: ResolutionSelector =
            ResolutionSelector
                .Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(1600, 1200),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                    ),
                ).build()
    }
}
