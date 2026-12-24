package org.pawtrace.core.domain.map

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.RegionId

/** Brings the maps that the user already has in a file (RF-OFF-05). */
public interface MapFileImporter {
    /**
     * Copies a file to the maps of the phone, if the app can draw it. Fails with [AppError.MapFileUnsupported] or
     * [AppError.MapFileDamaged] if it can not, and with [AppError.MapAreaTooBig] if it needs more than
     * [MapFileRequest.maxBytes].
     *
     * @param onProgress receives `null` if the size of the file is not known.
     * @param keep stores the map. Until it ends, nobody deletes the copy as something left over, and if it fails
     * the copy goes away.
     */
    public suspend fun import(
        request: MapFileRequest,
        onProgress: (DownloadProgress?) -> Unit,
        keep: suspend (ImportedMap) -> AppResult<Unit>,
    ): AppResult<Unit>
}

public data class MapFileRequest(
    public val id: RegionId,
    /** Where the user has it, as the file picker of the system says it. */
    public val address: String,
    public val maxBytes: Long,
)

/** What a file says about its map. */
public data class ImportedMap(
    public val name: String,
    public val look: MapLook,
    public val bounds: BoundingBox,
    public val zooms: IntRange,
    public val file: InstalledMap,
)
