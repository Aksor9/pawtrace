package org.pawtrace.feature.share.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** The squares of a QR code, with the white border that it needs. */
internal class QrCode private constructor(
    private val squares: BitMatrix,
) {
    /** How many there are on each side. */
    val size: Int get() = squares.width

    fun isDark(
        column: Int,
        row: Int,
    ): Boolean = squares[column, row]

    companion object {
        private const val BORDER = 4

        /** Version 30. The squares of a bigger one are too small on a phone for the camera of another one. */
        private const val MAX_SIZE = 137 + 2 * BORDER

        // It goes from a screen to a camera, so nothing covers or breaks it, and bigger squares help more.
        private val HINTS =
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to BORDER)

        /** `null` if [text] does not fit in a code that another phone can read. */
        fun of(text: String): QrCode? =
            try {
                // Without a size, each square is one point.
                val squares = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, HINTS)
                QrCode(squares).takeIf { it.size <= MAX_SIZE }
            } catch (_: WriterException) {
                null
            }
    }
}
