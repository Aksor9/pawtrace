package org.pawtrace.feature.map

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.GatewayStatus
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What comes from the mesh and from the storage. */
internal data class Scene(
    val statuses: List<SubjectStatus>,
    val tracks: Map<SubjectId, List<LatLonE7>>,
    val outing: Outing?,
    val gateway: GatewayStatus,
    val settings: AppSettings,
    val maps: List<OfflineRegion> = emptyList(),
) {
    fun toUiState(
        whereabouts: UserWhereabouts,
        choices: MapChoices,
        now: Instant,
    ): MapUiState {
        val user = whereabouts.place
        val items = statuses.map { it.seenFrom(user?.location?.position) }.sortedWith(choices.sort.order)
        return MapUiState(
            subjects = SubjectsState.Ready(items),
            tracks = tracks,
            user = user,
            availability = whereabouts.availability,
            gateway = gateway,
            outingDuration = outing?.let { (now - it.startedAt).coerceAtLeast(0.seconds) },
            choices = choices,
            maps = maps,
            units = settings[Defaults.UI_UNITS],
            hand = settings[Defaults.UI_DOMINANT_HAND],
        )
    }
}

private fun SubjectStatus.seenFrom(user: LatLonE7?): SubjectItem {
    val place = position?.fix?.position
    return if (user == null || place == null) {
        SubjectItem(this)
    } else {
        SubjectItem(this, Geodesy.distanceM(user, place), Geodesy.initialBearingDeg(user, place))
    }
}

/** What is not known goes last when looking for the nearest one, and first when looking for the forgotten one. */
private val SubjectSort.order: Comparator<SubjectItem>
    get() {
        val byName =
            compareBy<SubjectItem> {
                it.status.subject.name
                    .lowercase()
            }
        return when (this) {
            SubjectSort.NEAREST -> {
                compareBy<SubjectItem> { it.distanceM ?: Double.MAX_VALUE }.then(byName)
            }

            SubjectSort.OLDEST -> {
                compareByDescending<SubjectItem> { it.status.position?.age ?: Duration.INFINITE }.then(byName)
            }

            SubjectSort.NAME -> {
                byName
            }
        }
    }

internal fun MapInputs.scenes(): Flow<Scene> =
    combine(monitor.statuses, tracks.tracks, outings.active, gateway.status, settings.settings) {
        statuses,
        tracks,
        outing,
        gateway,
        settings,
        ->
        Scene(statuses, tracks, outing, gateway, settings)
    }.combine(regions.regions) { scene, maps -> scene.copy(maps = maps) }
