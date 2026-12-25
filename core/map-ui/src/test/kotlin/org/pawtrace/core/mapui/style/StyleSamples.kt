package org.pawtrace.core.mapui.style

import androidx.compose.ui.graphics.Color
import org.pawtrace.core.designsystem.theme.MapPalette
import org.pawtrace.core.mapui.MapColors
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus

private val green = Color(0xFF204020)
private val blue = Color(0xFF203060)

internal val sampleColors =
    MapColors(
        background = Color(0xFF102030),
        grid = Color.Gray,
        ink = Color.White,
        muted = Color.LightGray,
        accent = Color.Magenta,
        alert = Color.Red,
        map =
            MapPalette(
                ground =
                    MapPalette.Ground(
                        Color.Black,
                        green,
                        green,
                        green,
                        Color.Gray,
                        Color.White,
                        blue,
                        green,
                        blue,
                    ),
                lines =
                    List(9) {
                        Color.LightGray
                    }.let { MapPalette.Lines(it[0], it[1], it[2], it[3], it[4], it[5], it[6], it[7], it[8]) },
                labels = MapPalette.Labels(Color.White, Color.LightGray, Color.Cyan, Color.Black),
                relief =
                    MapPalette.Relief(
                        shade = Color.Black.copy(alpha = 0.5f),
                        light = Color.White,
                        strength = 0.4f,
                    ),
            ),
    )

/** A square of [halfSide] degrees around a place. */
internal fun region(
    id: String,
    kind: MapSourceKind = MapSourceKind.VECTOR,
    latitude: Double = 42.6,
    longitude: Double = 0.7,
    halfSide: Double = 0.1,
    maxZoom: Int = 14,
) = OfflineRegion(
    id = RegionId(id),
    sourceId = MapSourceId("source"),
    look = MapLook(kind, "© $id", MapLook.PROTOMAPS_V4.takeIf { kind == MapSourceKind.VECTOR }),
    name = id,
    bounds =
        BoundingBox(
            LatLonE7.ofDegrees(latitude - halfSide, longitude - halfSide),
            LatLonE7.ofDegrees(latitude + halfSide, longitude + halfSide),
        ),
    minZoom = 0,
    maxZoom = maxZoom,
    status = RegionStatus.COMPLETED,
    filePath = "/maps/$id.pmtiles",
)
