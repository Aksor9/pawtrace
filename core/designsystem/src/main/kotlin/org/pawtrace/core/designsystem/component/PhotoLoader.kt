package org.pawtrace.core.designsystem.component

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap

/** Opens the photos of the animals. The components do not read files: `:app` says how. */
fun interface PhotoLoader {
    /**
     * The photo with at least [side] pixels in its shortest side, if it has them. `null` if it can not be
     * opened.
     */
    suspend fun load(
        uri: String,
        side: Int,
    ): ImageBitmap?
}

val LocalPhotoLoader = staticCompositionLocalOf { PhotoLoader { _, _ -> null } }
