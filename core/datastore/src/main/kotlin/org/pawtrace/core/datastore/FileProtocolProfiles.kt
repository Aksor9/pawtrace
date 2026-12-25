package org.pawtrace.core.datastore

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfileValidator
import org.pawtrace.core.domain.protocol.ProtocolProfiles
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext

/**
 * A file that only exists if the user has changed something. It is small, and it is read at once when the app
 * starts, because everything that talks to a node needs it.
 */
class FileProtocolProfiles internal constructor(
    private val file: File,
    private val logger: Logger,
    private val io: CoroutineContext,
) : ProtocolProfiles {
    override val inUse: ProtocolProfile = read()

    private val next = MutableStateFlow(inUse)
    override val chosen: Flow<ProtocolProfile> = next

    override suspend fun choose(profile: ProtocolProfile): AppResult<Unit> =
        ProtocolProfileValidator.validate(profile).flatMap { valid ->
            // The next versions of the app can bring other values, and nobody asked to keep these.
            if (valid == DefaultProtocolProfile.value) reset() else change(valid) { file.writeText(valid.toJson()) }
        }

    override suspend fun reset(): AppResult<Unit> =
        change(DefaultProtocolProfile.value) {
            if (!file.delete() && file.exists()) throw IOException("The file is still there")
        }

    private suspend fun change(
        profile: ProtocolProfile,
        write: () -> Unit,
    ): AppResult<Unit> =
        withContext(io) {
            try {
                write()
                next.value = profile
                AppResult.Ok(Unit)
            } catch (e: IOException) {
                logger.log(LogLevel.ERROR, TAG, "Could not store the profile of the protocol", e)
                AppResult.Err(AppError.Storage("write protocol profile"))
            }
        }

    /** Without a file, or with one that is not valid any more, the app has to work all the same. */
    private fun read(): ProtocolProfile {
        if (!file.exists()) return DefaultProtocolProfile.value
        val stored =
            try {
                ProtocolProfile.fromJson(file.readText())
            } catch (e: IOException) {
                logger.log(LogLevel.ERROR, TAG, "Could not read the profile of the protocol", e)
                null
            }
        if (stored is AppResult.Err) {
            logger.log(LogLevel.WARN, TAG, "The profile of the protocol is not valid: ${stored.error}")
        }
        return (stored as? AppResult.Ok)?.value ?: DefaultProtocolProfile.value
    }

    companion object {
        private const val FILE_NAME = "protocol-profile.json"
        private const val TAG = "protocol"

        /** Call it once per process. */
        fun open(
            context: Context,
            logger: Logger,
            io: CoroutineContext,
        ): FileProtocolProfiles = FileProtocolProfiles(context.noBackupFilesDir.resolve(FILE_NAME), logger, io)
    }
}
