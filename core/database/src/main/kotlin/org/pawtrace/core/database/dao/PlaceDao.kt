package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.GeofenceEntity
import org.pawtrace.core.database.entity.UserMarkerEntity

@Dao
internal interface PlaceDao {
    @Query("SELECT * FROM geofence ORDER BY name")
    fun observeGeofences(): Flow<List<GeofenceEntity>>

    @Query("SELECT * FROM user_marker ORDER BY name")
    fun observeMarkers(): Flow<List<UserMarkerEntity>>

    @Upsert
    suspend fun upsert(geofences: List<GeofenceEntity>)

    @Upsert
    suspend fun upsert(marker: UserMarkerEntity)

    @Query("DELETE FROM geofence WHERE id = :id")
    suspend fun deleteGeofence(id: String): Int

    @Query("DELETE FROM user_marker WHERE id = :id")
    suspend fun deleteMarker(id: String): Int
}
