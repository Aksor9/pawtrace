package org.pawtrace.feature.share.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer

/** Finds a QR code in the pictures of a camera. Only for one thread at a time. */
internal class QrReader {
    private val reader =
        MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true,
                    // Another app can draw it in white on black.
                    DecodeHintType.ALSO_INVERTED to true,
                ),
            )
        }

    /**
     * Its text, or `null` if there is none that can be read, which is usual while the user points the camera.
     *
     * @param brightness one byte for each point, row by row.
     * @param rowBytes what each row takes. It can be more than [width].
     */
    fun read(
        brightness: ByteArray,
        rowBytes: Int,
        width: Int,
        height: Int,
    ): String? =
        try {
            val picture = PlanarYUVLuminanceSource(brightness, rowBytes, height, 0, 0, width, height, false)
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(picture))).text
        } catch (_: ReaderException) {
            null
        } finally {
            reader.reset()
        }
}
