package org.pawtrace.feature.offlinemaps.download

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.map.MapPlan
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.OfflineRegion

/** First the user chooses the area, and then what to download of it (UJ-03). */
@Immutable
data class DownloadMapUiState(
    /** `null` until they are known. */
    val maps: List<OfflineRegion>? = null,
    val user: LatLonE7? = null,
    val units: Units = Units.METRIC,
    val defaultRadiusKm: Int = Defaults.MAPS_DEFAULT_RADIUS_KM.default,
    val overview: Overview? = null,
    /** `null` while the user chooses the area. */
    val details: DownloadDetails? = null,
    /** Why the last thing that the user asked for did not work. */
    val error: AppError? = null,
)

/** A map of the whole world with little detail. Without it, nobody can find a place that has no map yet. */
sealed interface Overview {
    data class Offered(
        val estimate: Estimate,
    ) : Overview

    /** It is on its way. */
    data class Downloading(
        val progress: Float?,
    ) : Overview
}

@Immutable
data class DownloadDetails(
    val area: BoundingBox,
    val name: String,
    val sources: List<SourceChoice>,
    val maxZoom: Int,
    val zooms: IntRange,
    val estimate: Estimate,
) {
    val canDownload: Boolean
        get() = name.isNotBlank() && estimate is Estimate.Ready && estimate.plan.bytes != null
}

@Immutable
data class SourceChoice(
    val source: MapSource,
    val isChosen: Boolean,
    /** The user has to write the key of the provider first. */
    val needsKey: Boolean = false,
    /** The user added it, so the user can remove it. */
    val isOwn: Boolean = false,
)

/** What the download takes. */
sealed interface Estimate {
    /** There is nothing to measure. */
    data object Nothing : Estimate

    data object Measuring : Estimate

    data class Ready(
        val plan: MapPlan,
    ) : Estimate

    data class Failed(
        val error: AppError,
    ) : Estimate
}

sealed interface DownloadMapUiEvent {
    data class OverviewClicked(
        val name: String,
    ) : DownloadMapUiEvent

    /** The user prefers to go on without it. */
    data object OverviewDeclined : DownloadMapUiEvent

    /** @property name a first proposal. */
    data class AreaChosen(
        val area: BoundingBox,
        val name: String,
    ) : DownloadMapUiEvent

    /** Back to the map. */
    data object AreaReopened : DownloadMapUiEvent

    data class NameChanged(
        val name: String,
    ) : DownloadMapUiEvent

    data class SourceToggled(
        val id: MapSourceId,
    ) : DownloadMapUiEvent

    data class KeyWritten(
        val id: MapSourceId,
        val key: Secret,
    ) : DownloadMapUiEvent

    data class SourceRemoved(
        val id: MapSourceId,
    ) : DownloadMapUiEvent

    data class ZoomChosen(
        val maxZoom: Int,
    ) : DownloadMapUiEvent

    data object RetryClicked : DownloadMapUiEvent

    data object DownloadClicked : DownloadMapUiEvent
}

sealed interface DownloadMapUiEffect {
    /** The download goes on without this screen. */
    data object Close : DownloadMapUiEffect
}
