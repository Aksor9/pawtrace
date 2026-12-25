package org.pawtrace.core.domain.map

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId

/** Where maps can be downloaded from: the catalogue and what the user adds. */
public interface MapSourceRegistry {
    public val sources: Flow<List<MapSource>>

    /** Those of [sources] that the user added. */
    public val own: Flow<Set<MapSourceId>>

    /**
     * Adds a source of the user. Fails with [AppError.InvalidInput] if its identifier is taken, or if the user
     * has not said that they read the terms of the provider (SDD §12.3).
     */
    public suspend fun add(
        source: MapSource,
        areTermsAccepted: Boolean,
    ): AppResult<Unit>

    /** Removes a source of the user. Fails with [AppError.NotFound] for those of the catalogue. */
    public suspend fun remove(id: MapSourceId): AppResult<Unit>

    /** Downloads the catalogue again. If it fails, the previous one stays. */
    public suspend fun refresh(): AppResult<Unit>
}
