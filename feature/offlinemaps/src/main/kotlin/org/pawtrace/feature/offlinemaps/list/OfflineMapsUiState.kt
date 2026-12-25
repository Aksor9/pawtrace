package org.pawtrace.feature.offlinemaps.list

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.map.MapImport
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId

@Immutable
data class OfflineMapsUiState(
    /** `null` while they load. */
    val maps: List<ShownMap>? = null,
    val storage: MapStorage? = null,
    val import: MapImport = MapImport.None,
    /** Why the last thing that the user asked for did not work. */
    val error: AppError? = null,
)

@Immutable
data class ShownMap(
    val region: OfflineRegion,
    /** From 0 to 1, or `null` if it is not downloading or if it is not known yet. */
    val progress: Float? = null,
)

/** The room that the maps take, in bytes. */
@Immutable
data class MapStorage(
    val used: Long,
    /** As much as the user allows. */
    val quota: Long,
    val freeInPhone: Long,
)

sealed interface OfflineMapsUiEvent {
    /** The user chose it with the file picker of the system. */
    data class FilePicked(
        val address: String,
    ) : OfflineMapsUiEvent

    /** Stops the import, or closes the message of one that failed. */
    data object ImportCleared : OfflineMapsUiEvent

    data object ErrorCleared : OfflineMapsUiEvent

    /** What the user does with one map. */
    sealed interface OnMap : OfflineMapsUiEvent {
        val id: RegionId
    }

    /** Also to try again and to bring a newer map. */
    data class ResumeClicked(
        override val id: RegionId,
    ) : OnMap

    data class PauseClicked(
        override val id: RegionId,
    ) : OnMap

    /** The map that the region had before stays. */
    data class CancelClicked(
        override val id: RegionId,
    ) : OnMap

    data class DeleteConfirmed(
        override val id: RegionId,
    ) : OnMap

    data class Renamed(
        override val id: RegionId,
        val name: String,
    ) : OnMap

    data class KindChanged(
        override val id: RegionId,
        val kind: MapSourceKind,
    ) : OnMap
}
