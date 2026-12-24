package org.pawtrace.core.maps.download

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.maps.pmtiles.storing
import org.pawtrace.core.model.RegionId
import java.io.File
import java.io.IOException

/**
 * Where a download comes from, to go on with it another day. Meanwhile, the source can have published another
 * map in another address.
 *
 * @property address without the key of the user.
 * @property version of the map in the source.
 * @property failures how many times in a row the address did not answer.
 */
@Serializable
internal data class DownloadOrigin(
    val address: String,
    val version: String,
    val failures: Int = 0,
)

/** Keeps each origin beside what is half downloaded, so that they are deleted together. */
internal class DownloadOrigins(
    private val folder: File,
    private val io: CoroutineDispatcher,
) {
    suspend fun read(id: RegionId): DownloadOrigin? =
        withContext(io) {
            try {
                Json.decodeFromString<DownloadOrigin>(file(id).readText())
            } catch (_: IOException) {
                null
            } catch (_: SerializationException) {
                null
            }
        }

    /** If it can not be written, the next download starts again. */
    suspend fun write(
        id: RegionId,
        origin: DownloadOrigin,
    ): AppResult<Unit> = storing(io) { file(id).writeText(Json.encodeToString(origin)) }

    private fun file(id: RegionId) = File(folder, "${id.value}.origin")
}
