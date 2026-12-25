package org.pawtrace.feature.outings.card

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pawtrace.core.mapui.camera.MapCameraState
import java.io.ByteArrayOutputStream

/** Makes an image of what the card shows on the screen. */
@Composable
internal fun rememberCardCamera(map: MapCameraState): CardCamera {
    val layer = rememberGraphicsLayer()
    return remember(layer, map) { CardCamera(layer, map) }
}

internal class CardCamera(
    private val layer: GraphicsLayer,
    private val map: MapCameraState,
) {
    var isBusy by mutableStateOf(false)
        private set

    /** The map draws in a place of its own, which an image of the screen does not have. This goes over it. */
    var still: ImageBitmap? by mutableStateOf(null)
        private set

    val aim: Modifier =
        Modifier.drawWithContent {
            if (isBusy) {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            } else {
                drawContent()
            }
        }

    /** As PNG. */
    suspend fun take(hasMap: Boolean): ByteArray {
        try {
            if (hasMap) still = map.takePicture()
            isBusy = true
            // The first one starts to draw what has changed, and in the second one it has ended.
            repeat(2) { withFrameNanos {} }
            return layer.toImageBitmap().toPng()
        } finally {
            isBusy = false
            still = null
        }
    }

    private suspend fun ImageBitmap.toPng(): ByteArray =
        withContext(Dispatchers.Default) {
            ByteArrayOutputStream()
                .also {
                    asAndroidBitmap().compress(
                        Bitmap.CompressFormat.PNG,
                        BEST,
                        it,
                    )
                }.toByteArray()
        }

    private companion object {
        const val BEST = 100
    }
}
