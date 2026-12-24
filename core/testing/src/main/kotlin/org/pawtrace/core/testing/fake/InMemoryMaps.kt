package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId

public class InMemoryMapRegionStore : MapRegionStore {
    private val byId = MutableStateFlow(emptyMap<RegionId, OfflineRegion>())

    override val regions: Flow<List<OfflineRegion>> = byId.map { all -> all.values.sortedBy { it.name } }

    override suspend fun save(region: OfflineRegion): AppResult<Unit> = byId.put(region.id, region)

    override suspend fun delete(id: RegionId): AppResult<Unit> = byId.delete(id, "region")
}

/** @param remote the catalogue that [refresh] finds, or its error. */
public class InMemoryMapSourceRegistry(
    catalogue: List<MapSource> = emptyList(),
    private val remote: AppResult<List<MapSource>> = AppResult.Ok(catalogue),
) : MapSourceRegistry {
    private val catalogued = MutableStateFlow(catalogue)
    private val own = MutableStateFlow(emptyMap<MapSourceId, MapSource>())

    override val sources: Flow<List<MapSource>> =
        combine(catalogued, own) { fromCatalogue, added -> fromCatalogue + added.values }

    override suspend fun add(
        source: MapSource,
        areTermsAccepted: Boolean,
    ): AppResult<Unit> {
        val taken = source.id in own.value || catalogued.value.any { it.id == source.id }
        return when {
            !areTermsAccepted -> AppResult.Err(AppError.InvalidInput("terms"))
            taken -> AppResult.Err(AppError.InvalidInput("id"))
            else -> own.put(source.id, source)
        }
    }

    override suspend fun remove(id: MapSourceId): AppResult<Unit> = own.delete(id, "map source")

    override suspend fun refresh(): AppResult<Unit> =
        when (remote) {
            is AppResult.Ok -> {
                catalogued.value = remote.value
                DONE
            }

            is AppResult.Err -> {
                remote
            }
        }
}
