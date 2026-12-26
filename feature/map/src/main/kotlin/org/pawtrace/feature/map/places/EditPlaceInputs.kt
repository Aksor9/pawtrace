package org.pawtrace.feature.map.places

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.model.LatLonE7
import javax.inject.Inject

/** Where the editor of a place reads what is around it. */
class EditPlaceInputs
    @Inject
    constructor(
        val places: PlaceRepository,
        val settings: SettingsRepository,
        private val positions: PositionRepository,
        private val regions: MapRegionStore,
        private val locator: UserLocator,
    ) {
        /** @param id of the place that is in the editor, if there is one. It is not around itself. */
        fun around(id: String?): Flow<Around> =
            combine(
                places.geofences,
                places.markers,
                locator.whereabouts(LocationUse.MAP).map { it.place?.location?.position }.distinctUntilChanged(),
                regions.regions,
                settings.settings,
            ) { zones, markers, user, maps, settings ->
                Around(
                    zones.filterNot { it.id.value == id },
                    markers.filterNot { it.id.value == id },
                    user,
                    maps,
                    settings[Defaults.UI_UNITS],
                )
            }

        /** Where the animals were the last time. A new place is probably near them. */
        suspend fun lastPlaces(): List<LatLonE7> =
            positions.latest
                .first()
                .values
                .map { it.position }
    }
