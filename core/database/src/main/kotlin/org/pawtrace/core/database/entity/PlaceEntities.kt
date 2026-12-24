package org.pawtrace.core.database.entity

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import org.pawtrace.core.domain.place.GeoJson
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.UserMarker

@Entity(tableName = "geofence")
internal data class GeofenceEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** GeoJSON: a polygon, or the point in the middle of a circle. */
    val geometry: String,
    /** Only of a circle. */
    val radiusM: Double?,
) {
    fun toModel() =
        Geofence(
            GeofenceId(id),
            name,
            checkNotNull(GeoJson.read(geometry, radiusM)) { "Damaged geometry" },
        )
}

internal fun Geofence.toEntity() =
    GeofenceEntity(id.value, name, GeoJson.write(shape), (shape as? Geofence.Shape.Circle)?.radiusM)

@Entity(tableName = "user_marker")
internal data class UserMarkerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val iconKey: String,
    val latE7: Int,
    val lonE7: Int,
) {
    fun toModel() = UserMarker(MarkerId(id), name, iconKey, LatLonE7(latE7, lonE7))
}

internal fun UserMarker.toEntity() = UserMarkerEntity(id.value, name, iconKey, position.latE7, position.lonE7)
