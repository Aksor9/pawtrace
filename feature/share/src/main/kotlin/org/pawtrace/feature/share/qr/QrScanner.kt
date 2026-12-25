package org.pawtrace.feature.share.qr

import android.util.Size
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraUnavailableException
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.InitializationException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.awaitCancellation
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * What the back camera sees, and the text of each code in it. It needs the permission, and it turns the camera
 * off when it leaves the screen.
 *
 * @param onRead can come from any thread, and many times with the same code.
 */
@Composable
internal fun QrScanner(
    onRead: (String) -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val read by rememberUpdatedState(onRead)
    val failed by rememberUpdatedState(onFailed)
    var surface by remember { mutableStateOf<SurfaceRequest?>(null) }
    LaunchedEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        try {
            val works =
                ProcessCameraProvider
                    .awaitInstance(context)
                    .runUntilCancelled(owner, preview { surface = it }, analysis(executor) { read(it) })
            if (!works) failed()
        } catch (_: InitializationException) {
            failed()
        } finally {
            executor.shutdown()
        }
    }
    surface?.let { CameraXViewfinder(it, modifier) }
}

/** `false` if the phone has no camera that helps. Otherwise it only ends when it is cancelled. */
private suspend fun ProcessCameraProvider.runUntilCancelled(
    owner: LifecycleOwner,
    preview: Preview,
    analysis: ImageAnalysis,
): Boolean {
    if (!hasBackCamera()) return false
    try {
        bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        awaitCancellation()
    } catch (_: IllegalArgumentException) {
        return false
    } finally {
        unbind(preview, analysis)
    }
}

private fun ProcessCameraProvider.hasBackCamera(): Boolean =
    try {
        hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
    } catch (_: CameraUnavailableException) {
        false
    }

private fun preview(onSurface: (SurfaceRequest) -> Unit): Preview =
    Preview.Builder().build().apply { setSurfaceProvider(onSurface) }

private fun analysis(
    executor: Executor,
    onRead: (String) -> Unit,
): ImageAnalysis {
    // The usual 640 x 480 has too few points for a code with many animals.
    val resolution = ResolutionStrategy(Size(WIDTH, HEIGHT), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
    val reader = QrReader()
    return ImageAnalysis
        .Builder()
        .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(resolution).build())
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
        .apply { setAnalyzer(executor) { picture -> picture.use { reader.read(it)?.let(onRead) } } }
}

/** The first plane of a picture is its brightness, which is all that a code needs. */
private fun QrReader.read(picture: ImageProxy): String? {
    val plane = picture.planes.first()
    val brightness = ByteArray(plane.buffer.remaining()).also { plane.buffer.get(it) }
    return read(brightness, plane.rowStride, picture.width, picture.height)
}

private const val WIDTH = 1920
private const val HEIGHT = 1080
