package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.UserMarker

/** What the user has drawn on the map: zones for the alerts (RF-ALR-05) and markers (RF-MAP-11). */
public interface PlaceRepository {
    /** By name. */
    public val geofences: Flow<List<Geofence>>

    /** By name. */
    public val markers: Flow<List<UserMarker>>

    /** Creates them or replaces those with the same identifier, all or none. */
    public suspend fun saveGeofences(geofences: List<Geofence>): AppResult<Unit>

    /** Creates the marker or replaces the one with the same identifier. */
    public suspend fun saveMarker(marker: UserMarker): AppResult<Unit>

    /** Fails with [AppError.NotFound]. It does not look at the rules: that is what the `PlaceKeeper` is for. */
    public suspend fun deleteGeofence(id: GeofenceId): AppResult<Unit>

    /** As [deleteGeofence]. */
    public suspend fun deleteMarker(id: MarkerId): AppResult<Unit>
}
