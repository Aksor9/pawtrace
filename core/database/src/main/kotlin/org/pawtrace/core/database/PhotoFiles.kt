package org.pawtrace.core.database

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.PhotoStore
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.CoroutineContext
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.uuid.Uuid

/** Keeps the photos as files of the app, where neither the gallery nor other apps see them. */
internal class PhotoFiles(
    private val resolver: ContentResolver,
    private val folder: File,
    private val io: CoroutineContext,
) : PhotoStore {
    override suspend fun add(source: String): AppResult<String> =
        withContext(io) {
            val picture = read(Uri.parse(source))
            if (picture == null) AppResult.Err(AppError.PictureUnreadable) else write(picture)
        }

    override suspend fun keepOnly(used: Set<String>): AppResult<Unit> =
        withContext(io) {
            val leftovers = folder.listFiles().orEmpty().filterNot { it.address in used }
            // All of them are tried, although one fails.
            if (leftovers.count { !it.delete() } == 0) AppResult.Ok(Unit) else failure("delete photos")
        }

    /** `null` if there is no picture there that this phone can open. */
    private fun read(source: Uri): Bitmap? =
        try {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open(source) { BitmapFactory.decodeStream(it, null, size) }
            // Only as many pixels as needed: the camera of a phone gives tens of millions.
            val options = BitmapFactory.Options()
            options.inSampleSize = max(1, max(size.outWidth, size.outHeight) / MAX_SIDE).takeHighestOneBit()
            val turn = open(source) { ExifInterface(it).turn() }
            open(source) { BitmapFactory.decodeStream(it, null, options) }?.fitted()?.turned(turn)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            // Android lends the picture for a while, and it can be over.
            null
        }

    private fun <T> open(
        source: Uri,
        block: (InputStream) -> T,
    ): T? = resolver.openInputStream(source)?.use(block)

    private fun write(picture: Bitmap): AppResult<String> {
        val file = folder.resolve("${Uuid.random()}.jpg")
        return try {
            folder.mkdirs()
            // Only the pixels are written, so there is no trace of the metadata.
            val isWritten = file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            if (isWritten) AppResult.Ok(file.address) else failure("save photo")
        } catch (_: IOException) {
            failure("save photo")
        }
    }

    private fun failure(operation: String) = AppResult.Err(AppError.Storage(operation))

    private val File.address: String get() = Uri.fromFile(this).toString()

    private companion object {
        /** Enough for the whole width of a phone. */
        const val MAX_SIDE = 1024
        const val QUALITY = 85
    }

    private fun Bitmap.fitted(): Bitmap {
        val ratio = MAX_SIDE.toFloat() / max(width, height)
        if (ratio >= 1) return this
        return Bitmap.createScaledBitmap(this, (width * ratio).roundToInt(), (height * ratio).roundToInt(), true)
    }
}

/** The camera saves the pixels as its sensor sees them, and says apart how to turn them. */
private fun ExifInterface.turn() =
    Matrix().apply {
        postRotate(rotationDegrees.toFloat())
        if (isFlipped) postScale(-1f, 1f)
    }

private fun Bitmap.turned(matrix: Matrix?): Bitmap =
    if (matrix == null || matrix.isIdentity) this else Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
