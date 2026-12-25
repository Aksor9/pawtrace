package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint

/** Where the user went in each outing (RF-EST-04). It goes away with the outing. */
public interface UserTrackRepository {
    /** Oldest first. The speed is not stored. */
    public fun ofOuting(id: OutingId): Flow<List<UserLocation>>

    /** First those that an outing already has, maybe none, and then only the new ones. */
    public fun arrivals(id: OutingId): Flow<List<UserLocation>>

    /**
     * Does nothing if there is already one of the same moment. Fails with [AppError.NotFound] if the outing does
     * not exist.
     */
    public suspend fun add(point: UserTrackPoint): AppResult<Unit>
}
