package org.pawtrace.feature.map

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.pawtrace.core.domain.activity.OutingActivity
import org.pawtrace.core.domain.alert.isSomeLeashInactive
import org.pawtrace.core.domain.freshness.FreshnessCalculator
import org.pawtrace.core.domain.map.MapLayer
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.domain.nodes.NodeFilter
import org.pawtrace.core.domain.nodes.NodeSelection
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.GatewayStatus
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.UserMarker
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What comes from the mesh and from the storage. */
internal data class Scene(
    val statuses: List<SubjectStatus>,
    val tracks: Map<SubjectId, List<LatLonE7>>,
    val situation: Situation,
    val gateway: GatewayStatus,
    val settings: AppSettings,
    val surroundings: Surroundings,
) {
    fun toUiState(
        whereabouts: UserWhereabouts,
        choices: MapChoices,
        now: Instant,
    ): MapUiState {
        val user = whereabouts.place
        val outing = situation.outing
        val items = statuses.map { itemOf(it, user?.location?.position) }.sortedWith(choices.sort.order)
        val layers = MapLayer.entries.filter { settings[it.setting] }.toSet()
        val leashes = surroundings.rules.isSomeLeashInactive(outing != null, user, surroundings.markerPositions)
        return MapUiState(
            subjects = SubjectsState.Ready(items),
            tracks = tracks.takeIf { MapLayer.TRACKS in layers }.orEmpty(),
            user = user,
            availability = whereabouts.availability,
            gateway = gateway,
            outingDuration = outing?.let { (now - it.startedAt).coerceAtLeast(0.seconds) },
            choices = choices,
            layers = layers,
            maps = surroundings.maps.filter { it.layer in layers },
            zones = surroundings.zones.takeIf { MapLayer.ZONES in layers }.orEmpty(),
            markers = surroundings.markers.takeIf { MapLayer.MARKERS in layers }.orEmpty(),
            nodes = surroundings.nodesOfOthers(settings, now).takeIf { MapLayer.NODES in layers }.orEmpty(),
            isLeashInactive = items.isNotEmpty() && leashes,
            units = settings[Defaults.UI_UNITS],
            hand = settings[Defaults.UI_DOMINANT_HAND],
            keepsScreenOn = settings[Defaults.UI_KEEP_SCREEN_ON],
        )
    }

    private fun itemOf(
        status: SubjectStatus,
        user: LatLonE7?,
    ): SubjectItem {
        val item = status.seenFrom(user)
        val stats = situation.activity?.animals?.get(item.id)
        return item.copy(coveredM = stats?.takeIf { it.quality.interval != null }?.distanceM)
    }
}

/** What is going on, if there is an outing in progress. */
internal data class Situation(
    val outing: Outing?,
    val activity: OutingActivity?,
)

/** What is on the map besides the animals. */
internal data class Surroundings(
    val zones: List<Geofence>,
    val markers: List<UserMarker>,
    val nodes: List<KnownNode>,
    val rules: List<AlertRule>,
    val maps: List<OfflineRegion>,
) {
    val markerPositions: Map<MarkerId, LatLonE7> get() = markers.associate { it.id to it.position }

    /** That of the user goes with the user, so it says nothing new. */
    fun nodesOfOthers(
        settings: AppSettings,
        now: Instant,
    ): List<SeenNode> =
        UNASSIGNED
            .of(nodes.filterNot { it.isGateway }, recent = now - settings[Defaults.UI_NODES_HEARD_WITHIN_MIN].minutes)
            .mapNotNull { known ->
                known.position?.let { SeenNode(known.node.displayName, it.position, FreshnessCalculator.age(it, now)) }
            }

    private companion object {
        val UNASSIGNED = NodeSelection(setOf(NodeFilter.UNASSIGNED, NodeFilter.WITH_GPS, NodeFilter.HEARD_RECENTLY))
    }
}

private val OfflineRegion.layer: MapLayer
    get() = if (look.kind == MapSourceKind.ELEVATION) MapLayer.RELIEF else MapLayer.BASE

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

internal fun MapInputs.scenes(): Flow<Scene> {
    val surroundings =
        combine(places.geofences, places.markers, nodes.nodes, alerts.rules, regions.regions, ::Surroundings)
    val situation = combine(outings.active, activity.activity, ::Situation)
    val rest = combine(situation, gateway.status, settings.settings, ::Triple)
    return combine(monitor.statuses, tracks.tracks, rest, surroundings) { statuses, tracks, now, around ->
        val (situation, gateway, settings) = now
        Scene(statuses, tracks, situation, gateway, settings, around)
    }
}
