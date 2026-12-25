package org.pawtrace.feature.offlinemaps.download

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.map.MapKeys
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.map.RegionDownload
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.OfflineRegion
import javax.inject.Inject

/** What the choice of a map needs to know. */
class DownloadMapInputs
    @Inject
    constructor(
        regions: MapRegionStore,
        download: RegionDownload,
        users: UserLocator,
        settings: SettingsRepository,
        offer: SourceOffer,
    ) {
        val maps: Flow<List<OfflineRegion>> = regions.regions
        val current = download.current
        val settings: Flow<AppSettings> = settings.settings
        val sources: Flow<List<OfferedSource>> = offer.sources
        val user: Flow<LatLonE7?> =
            users.whereabouts(LocationUse.MAP).map { it.place?.location?.position }.distinctUntilChanged()
    }

class OfferedSource(
    val source: MapSource,
    val needsKey: Boolean,
    val isOwn: Boolean,
)

/** The sources of the catalogue and those of the user, with their keys. */
class SourceOffer
    @Inject
    constructor(
        private val registry: MapSourceRegistry,
        private val keys: MapKeys,
    ) {
        /** The store of the keys does not say when they change. */
        private val changes = MutableStateFlow(0)

        val sources: Flow<List<OfferedSource>> =
            combine(registry.sources, registry.own, changes) { all, own, _ ->
                all.map { source ->
                    val needsKey = source.policy.requiresApiKey && keys.has(source.id).getOrNull() != true
                    OfferedSource(source, needsKey, isOwn = source.id in own)
                }
            }

        suspend fun save(
            id: MapSourceId,
            key: Secret,
        ): AppResult<Unit> = keys.save(id, key).map { changes.update { it + 1 } }

        /** Nobody could use its key without it. */
        suspend fun remove(id: MapSourceId): AppResult<Unit> {
            keys.delete(id)
            return registry.remove(id)
        }
    }
