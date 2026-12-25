package org.pawtrace.core.maps.terrain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import org.pawtrace.core.maps.pmtiles.malformed
import kotlin.math.floor

/** The heights of a relief tile. */
internal class TerrainTile private constructor(
    private val size: Int,
    private val colors: IntArray,
) {
    /**
     * In metres, between the four nearest pixels, or a slope would be a stair.
     *
     * @param x from the west side of the tile, as a fraction of it.
     * @param y from the north side.
     */
    fun heightM(
        x: Double,
        y: Double,
    ): Double {
        // The height of a pixel is that of its centre. Out of the last ones there is another tile.
        val column = (x * size - HALF_PIXEL).coerceIn(0.0, size - 1.0)
        val row = (y * size - HALF_PIXEL).coerceIn(0.0, size - 1.0)
        val west = floor(column).toInt()
        val north = floor(row).toInt()
        val top = mix(at(west, north), at(west + 1, north), column - west)
        val bottom = mix(at(west, north + 1), at(west + 1, north + 1), column - west)
        return mix(top, bottom, row - north)
    }

    private fun mix(
        from: Double,
        to: Double,
        part: Double,
    ) = from + (to - from) * part

    /** The Terrarium format: red × 256 + green + blue / 256 - 32768. */
    private fun at(
        column: Int,
        row: Int,
    ): Double {
        val color = colors[row.coerceAtMost(size - 1) * size + column.coerceAtMost(size - 1)]
        return Color.red(color) * STEP + Color.green(color) + Color.blue(color) / STEP - LOWEST_M
    }

    companion object {
        private const val HALF_PIXEL = 0.5
        private const val STEP = 256.0
        private const val LOWEST_M = 32_768

        /** Twice the biggest tiles that exist. A small file can be an enormous picture. */
        private const val MAX_SIZE = 1_024

        /** @throws org.pawtrace.core.maps.pmtiles.UnreadablePmtiles if it is not a square picture. */
        fun decode(content: ByteArray): TerrainTile {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(content, 0, content.size, options)
            val size = options.outWidth
            if (size !in 1..MAX_SIZE || options.outHeight != size) malformed("Not a tile of $size pixels")
            options.inJustDecodeBounds = false
            options.inPreferredConfig = Bitmap.Config.ARGB_8888
            // The colours are numbers, so nothing can touch them.
            options.inPremultiplied = false
            val picture =
                BitmapFactory.decodeByteArray(content, 0, content.size, options) ?: malformed("Not a picture")
            val colors = IntArray(size * size)
            picture.getPixels(colors, 0, size, 0, 0, size, size)
            picture.recycle()
            return TerrainTile(size, colors)
        }
    }
}
