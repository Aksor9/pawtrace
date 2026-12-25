package org.pawtrace.core.domain.map

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId

/** Map regions stored in the phone. */
public interface MapRegionStore {
    /** Sorted by name. */
    public val regions: Flow<List<OfflineRegion>>

    /** Creates the region or replaces the one with the same identifier. */
    public suspend fun save(region: OfflineRegion): AppResult<Unit>

    /**
     * Changes the region in one step, so that nobody else changes it in the middle. If it stops using a file,
     * that file is deleted. Fails with [AppError.NotFound] if it does not exist.
     *
     * @param change gives `null` to leave it as it is.
     * @return the region if it changed, or `null`.
     */
    public suspend fun update(
        id: RegionId,
        change: (OfflineRegion) -> OfflineRegion?,
    ): AppResult<OfflineRegion?>

    /** Deletes the region and its file. Fails with [AppError.NotFound] if it does not exist. */
    public suspend fun delete(id: RegionId): AppResult<Unit>
}
