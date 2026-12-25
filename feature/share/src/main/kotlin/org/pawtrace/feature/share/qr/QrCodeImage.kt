package org.pawtrace.feature.share.qr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlin.math.floor

/** Always black on white, whatever the theme: many cameras do not read the opposite. */
@Composable
internal fun QrCodeImage(
    code: QrCode,
    description: String,
    modifier: Modifier = Modifier,
) = Canvas(
    modifier
        .fillMaxWidth()
        .aspectRatio(1f)
        .background(Color.White)
        .semantics {
            contentDescription = description
            role = Role.Image
        },
) {
    // Whole pixels, so that all squares are equal.
    val side = floor(size.width / code.size)
    val margin = floor((size.width - side * code.size) / 2)
    for (row in 0 until code.size) {
        for (column in 0 until code.size) {
            if (code.isDark(column, row)) {
                drawRect(Color.Black, Offset(margin + column * side, margin + row * side), Size(side, side))
            }
        }
    }
}
