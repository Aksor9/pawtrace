package org.pawtrace.feature.outings.route

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.pawtrace.core.domain.activity.OutingRoutes
import org.pawtrace.core.domain.activity.RouteBook
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.OutingId
import javax.inject.Inject

/** Where the screens of an outing read what goes on their map. */
class OutingMaps
    @Inject
    constructor(
        private val routes: RouteBook,
        private val regions: MapRegionStore,
    ) {
        /** Without [OutingMap.routes] if the outing does not exist. */
        fun of(id: OutingId): Flow<OutingMap> = combine(routes.routes(id), regions.regions, ::OutingMap)
    }

@Immutable
data class OutingMap(
    val routes: OutingRoutes? = null,
    val regions: List<OfflineRegion> = emptyList(),
)
