package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.geo.contains
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion

/** Looks at all that an outing needs (RF-SAL-01). */
public class OutingChecks(
    private val monitor: SubjectStatusMonitor,
    private val nodes: NodeRepository,
    private val gateway: GatewayMonitor,
    private val regions: MapRegionStore,
    private val locator: UserLocator,
    private val notifier: Notifier,
) {
    /**
     * It changes as things get ready. Android does not announce the permissions, so collect it again when the
     * user comes back from the settings of the phone.
     */
    public val checklist: Flow<Checklist> =
        flow {
            val notifications = NotificationCheck(notifier.access())
            emitAll(
                combine(
                    monitor.statuses,
                    nodes.assignments,
                    gateway.status,
                    regions.regions,
                    locator.whereabouts(LocationUse.MAP),
                ) { statuses, worn, gateway, regions, whereabouts ->
                    val wearers = worn.filter { it.isActive }.map { it.subjectId }.toSet()
                    Checklist(
                        gateway = GatewayCheck(gateway),
                        animals = statuses.map { AnimalCheck(it, hasTracker = it.subject.id in wearers) },
                        map = MapCheck(coverage(regions, whereabouts, statuses)),
                        location = LocationCheck(whereabouts),
                        notifications = notifications,
                    )
                },
            )
        }

    /** Before leaving, the animals are with the user. */
    private fun coverage(
        regions: List<OfflineRegion>,
        whereabouts: UserWhereabouts,
        animals: List<SubjectStatus>,
    ): MapCoverage {
        val maps = regions.filter { it.isDetailed }
        val animal = animals.mapNotNull { it.position }.minByOrNull { it.age }
        val place = whereabouts.place?.location?.position ?: animal?.fix?.position
        return when {
            maps.isEmpty() -> MapCoverage.NONE
            place == null -> MapCoverage.UNKNOWN_PLACE
            maps.any { place in it.bounds } -> MapCoverage.HERE
            else -> MapCoverage.ELSEWHERE
        }
    }

    /** A map of the whole world has no paths, and the elevations alone are not a map. */
    private val OfflineRegion.isDetailed: Boolean
        get() = filePath != null && look.kind != MapSourceKind.ELEVATION && !bounds.isWorld
}
