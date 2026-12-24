package org.pawtrace.feature.map

import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.repository.OutingRepository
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
        val settings: SettingsRepository,
        val clock: Clock,
    )
