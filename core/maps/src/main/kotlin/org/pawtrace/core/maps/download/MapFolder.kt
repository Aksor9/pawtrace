package org.pawtrace.core.maps.download

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.MapSpace
import org.pawtrace.core.domain.map.RegionBytes
import org.pawtrace.core.maps.pmtiles.storing
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/**
 * The files of the maps. Those that are ready are in [root], as `<region>.<number>.pmtiles`, and what is
 * half downloaded is in another folder inside it.
 */
internal class MapFolder(
    private val root: File,
    private val io: CoroutineDispatcher,
) {
    val unfinished = File(root, "unfinished")
    private val busy = ConcurrentHashMap.newKeySet<RegionId>()

    /** Where the map of [id] goes until it is checked. */
    suspend fun target(id: RegionId): File =
        withContext(io) {
            unfinished.mkdirs()
            File(unfinished, "${id.value}.$EXTENSION")
        }

    /**
     * Gives the map of [target] its final place. It is never that of the previous map, which can be on screen:
     * who draws it keeps parts of it in memory, and they are not those of the new one.
     */
    suspend fun install(
        id: RegionId,
        target: File,
    ): AppResult<File> =
        storing(io) {
            val place =
                generateSequence(
                    1,
                ) { it + 1 }.map { File(root, "${id.value}.$it.$EXTENSION") }.first { !it.exists() }
            Files.move(target.toPath(), place.toPath(), StandardCopyOption.ATOMIC_MOVE)
            discardUnfinished(id)
            place
        }

    suspend fun space(): MapSpace = withContext(io) { MapSpace(files().sumOf { it.length() }, root.usableSpace) }

    suspend fun bytesOf(id: RegionId): RegionBytes =
        withContext(io) {
            val (halves, maps) = files().filter { it.region == id }.partition { it.parentFile == unfinished }
            RegionBytes(installed = maps.sumOf { it.length() }, unfinished = halves.sumOf { it.length() })
        }

    /** Deletes all of [id] except [kept]. */
    suspend fun discard(
        id: RegionId,
        kept: String?,
    ) = delete { it.region == id && it.path != kept }

    suspend fun discardUnfinished(id: RegionId) = delete { it.region == id && it.parentFile == unfinished }

    /** While [action] works, [tidy] leaves the files of [id] alone, although no region has them yet. */
    suspend fun <T> keeping(
        id: RegionId,
        action: suspend () -> T,
    ): T {
        busy += id
        return try {
            action()
        } finally {
            busy -= id
        }
    }

    /** Deletes what no region needs. */
    suspend fun tidy(regions: List<OfflineRegion>) {
        val maps = regions.mapNotNull { it.filePath }.toSet()
        val halves = regions.filterNot { it.status in ENDED }.map { it.id }.toSet()
        delete { file ->
            file.region !in busy && if (file.parentFile == unfinished) file.region !in halves else file.path !in maps
        }
    }

    private suspend fun delete(isUseless: (File) -> Boolean) =
        withContext(io) { files().filter(isUseless).forEach { it.delete() } }

    private fun files(): List<File> {
        root.mkdirs()
        return root.walk().filter { it.isFile }.toList()
    }

    private val File.region get() = RegionId(name.substringBefore('.'))

    private companion object {
        const val EXTENSION = "pmtiles"

        /** They do not go on from what is half downloaded. */
        val ENDED = setOf(RegionStatus.COMPLETED, RegionStatus.OUTDATED, RegionStatus.CANCELLED)
    }
}
