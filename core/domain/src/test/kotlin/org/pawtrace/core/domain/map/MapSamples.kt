package org.pawtrace.core.domain.map

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MapSourcePolicy
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import kotlin.test.assertIs

internal val source =
    MapSource(
        id = MapSourceId("basemap"),
        names = mapOf("en" to "Base map"),
        kind = MapSourceKind.VECTOR,
        strategy = DownloadStrategy.PMTILES_EXTRACT,
        urls = listOf("https://example.org/map.pmtiles"),
        attribution = "© OpenStreetMap",
        license = "ODbL-1.0",
        policy = MapSourcePolicy(true, 15, 5_000_000, requiresApiKey = false, termsUrl = "https://example.org"),
    )

internal val ordesa =
    OfflineRegion(
        id = RegionId("1"),
        sourceId = source.id,
        look = source.look,
        name = "Ordesa",
        bounds = BoundingBox(LatLonE7.ofDegrees(42.5, -0.2), LatLonE7.ofDegrees(42.8, 0.2)),
        minZoom = 0,
        maxZoom = 14,
        status = RegionStatus.QUEUED,
    )

internal fun <T> AppResult<T>.ok(): T = assertIs<AppResult.Ok<T>>(this).value
