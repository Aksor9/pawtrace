package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.PawTraceTheme

/** The animal in its colour, with its photo, its icon or its initial. */
@Composable
fun SubjectAvatar(
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    photoUri: String? = null,
    size: Dp = AVATAR_SIZE,
) {
    val background = PawTraceTheme.subjectColor(color)
    val photo = rememberPhoto(photoUri, size)
    Box(
        modifier
            .size(size)
            .background(background, CircleShape)
            // Its colour can be the same as that of the screen.
            .border(PawTraceTheme.borders.normal, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .clearAndSetSemantics {},
        Alignment.Center,
    ) {
        if (photo == null) {
            Emblem(name, icon, PawTraceTheme.subjectInks.over(background), size)
        } else {
            // The colour stays around the photo, because it is what tells the animal on the map.
            Image(
                photo,
                contentDescription = null,
                Modifier.size(size).padding(size * PHOTO_MARGIN).clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun Emblem(
    name: String,
    icon: Painter?,
    color: Color,
    size: Dp,
) {
    if (icon != null) {
        Icon(icon, contentDescription = null, Modifier.size(size * ICON_SCALE), tint = color)
    } else {
        // It has to fit in the circle, whatever the size of the font.
        val fontSize = with(LocalDensity.current) { (size * INITIAL_SCALE).toSp() }
        val style = MaterialTheme.typography.titleLarge.copy(fontSize = fontSize, lineHeight = fontSize)
        Text(name.take(1).uppercase(), color = color, style = style)
    }
}

/** `null` until it is open, and if there is none. */
@Composable
private fun rememberPhoto(
    uri: String?,
    size: Dp,
): ImageBitmap? {
    val loader = LocalPhotoLoader.current
    val side = with(LocalDensity.current) { size.roundToPx() }
    val photo by produceState<ImageBitmap?>(null, uri, side, loader) {
        value = uri?.let { loader.load(it, side) }
    }
    return photo
}

internal val AVATAR_SIZE = 48.dp
private const val ICON_SCALE = 0.58f
private const val INITIAL_SCALE = 0.46f
private const val PHOTO_MARGIN = 0.07f
