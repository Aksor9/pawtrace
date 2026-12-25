package org.pawtrace.core.maps.importing

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import java.io.Closeable
import java.io.FileNotFoundException
import java.io.IOException

/** The files that the user picks can be of any app, and that app can say no at any moment. */
internal class ContentFiles(
    private val context: Context,
    private val io: CoroutineDispatcher,
) {
    /** [action] with what [open] gives, which is `null` if there is no such file. */
    suspend fun <S : Closeable, T> use(
        address: String,
        open: ContentResolver.(Uri) -> S?,
        action: suspend (S) -> AppResult<T>,
    ): AppResult<T> =
        withContext(io) {
            try {
                context.contentResolver.open(Uri.parse(address))?.use { action(it) } ?: GONE
            } catch (_: FileNotFoundException) {
                GONE
            } catch (_: IOException) {
                AppResult.Err(AppError.Storage("use file"))
            } catch (_: SecurityException) {
                GONE
            }
        }

    private companion object {
        val GONE = AppResult.Err(AppError.NotFound("file"))
    }
}
