package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.AnimalRecord
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.domain.tracking.WatchedAnimal
import org.pawtrace.core.geo.contains
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import kotlin.time.Duration.Companion.seconds

/** Looks at all that an outing needs (RF-SAL-01). */
public class OutingChecks(
    private val monitor: SubjectStatusMonitor,
    private val gateway: GatewayMonitor,
    private val regions: MapRegionStore,
    private val locator: UserLocator,
    private val notifier: Notifier,
    private val settings: SettingsRepository,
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
                    monitor.watched,
                    gateway.status,
                    regions.regions,
                    locator.whereabouts(LocationUse.MAP),
                    settings.settings,
                ) { animals, gateway, regions, whereabouts, global ->
                    val info = (gateway.connection as? ConnectionState.Ready)?.gateway
                    Checklist(
                        gateway = GatewayCheck(gateway),
                        animals = animals.map { it.check(global, info) },
                        map = MapCheck(coverage(regions, whereabouts, animals.map { it.status })),
                        location = LocationCheck(whereabouts),
                        notifications = notifications,
                    )
                },
            )
        }

    private fun WatchedAnimal.check(
        global: AppSettings,
        gateway: GatewayInfo?,
    ) = AnimalCheck(status, record.outingMode(global, gateway), record.missingDetails(global))

    private fun AnimalRecord.outingMode(
        global: AppSettings,
        gateway: GatewayInfo?,
    ): OutingModeCheck? {
        if (tracker == null) return null
        val interval = global[Defaults.CMD_OUTING_MODE_INTERVAL_SEC].seconds
        return OutingModeCheck(own(global).outingModeEnabled.value, interval, isChannelPublic(gateway))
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
