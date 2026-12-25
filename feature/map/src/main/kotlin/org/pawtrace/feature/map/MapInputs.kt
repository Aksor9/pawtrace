package org.pawtrace.feature.map

import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.activity.LiveActivity
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import javax.inject.Inject

/** Where the map screen reads what it shows. */
class MapInputs
    @Inject
    constructor(
        val monitor: SubjectStatusMonitor,
        val tracks: SubjectTracks,
        val gateway: GatewayMonitor,
        val outings: OutingRepository,
        val activity: LiveActivity,
        val regions: MapRegionStore,
        val places: PlaceRepository,
        val nodes: NodeDirectory,
        val alerts: AlertRepository,
        val settings: SettingsRepository,
        val clock: Clock,
    )
