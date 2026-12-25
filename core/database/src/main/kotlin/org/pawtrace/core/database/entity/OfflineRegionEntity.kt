package org.pawtrace.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import kotlin.time.Instant

/** [sourceId] is not a foreign key: a region outlives the catalogue that it came from. */
@Entity(tableName = "offline_region")
internal data class OfflineRegionEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    @ColumnInfo(defaultValue = "VECTOR") val kind: MapSourceKind,
    val styleFamily: String?,
    @ColumnInfo(defaultValue = "© OpenStreetMap contributors") val attribution: String,
    val name: String,
    val southE7: Int,
    val westE7: Int,
    val northE7: Int,
    val eastE7: Int,
    val minZoom: Int,
    val maxZoom: Int,
    val status: RegionStatus,
    val filePath: String?,
    val sizeBytes: Long,
    val version: String?,
    val downloadedAt: Instant?,
    val errorCode: String?,
) {
    fun toModel() =
        OfflineRegion(
            id = RegionId(id),
            sourceId = MapSourceId(sourceId),
            look = MapLook(kind, attribution, styleFamily),
            name = name,
            bounds = BoundingBox(LatLonE7(southE7, westE7), LatLonE7(northE7, eastE7)),
            minZoom = minZoom,
            maxZoom = maxZoom,
            status = status,
            filePath = filePath,
            sizeBytes = sizeBytes,
            version = version,
            downloadedAt = downloadedAt,
            errorCode = errorCode,
        )
}

internal fun OfflineRegion.toEntity() =
    OfflineRegionEntity(
        id = id.value,
        sourceId = sourceId.value,
        kind = look.kind,
        styleFamily = look.styleFamily,
        attribution = look.attribution,
        name = name,
        southE7 = bounds.southWest.latE7,
        westE7 = bounds.southWest.lonE7,
        northE7 = bounds.northEast.latE7,
        eastE7 = bounds.northEast.lonE7,
        minZoom = minZoom,
        maxZoom = maxZoom,
        status = status,
        filePath = filePath,
        sizeBytes = sizeBytes,
        version = version,
        downloadedAt = downloadedAt,
        errorCode = errorCode,
    )
