package org.pawtrace.core.domain.map

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import kotlin.uuid.Uuid

/** The maps of an area that the user can download, once they know what they take (RF-OFF-02). */
public data class MapPlan(
    public val area: BoundingBox,
    public val parts: List<MapPart>,
    /** All the parts together. `null` if they are over a limit. */
    public val bytes: Long?,
    public val isExact: Boolean,
    /** The limit that they are over. */
    public val problem: AppError?,
    /** The most detail that would fit, if there is one. */
    public val bestZoom: Int?,
) {
    internal fun regions(name: String): List<OfflineRegion> =
        parts.map { (source, maxZoom) ->
            OfflineRegion(
                id = RegionId(Uuid.random().toString()),
                sourceId = source.id,
                look = source.look,
                name = name.trim(),
                bounds = area,
                minZoom = 0,
                maxZoom = maxZoom,
                status = RegionStatus.QUEUED,
            )
        }
}

public data class MapPart(
    public val source: MapSource,
    /** Not more than the source allows. */
    public val maxZoom: Int,
)

/** Says what a download takes and if it fits, before it begins (SDD §12.5). */
public class MapPlanner(
    private val limits: MapLimits,
    private val downloader: MapDownloader,
) {
    /** Measures the maps of [area] with each detail that some of the [sources] allows, up to [maxZoom]. */
    public suspend fun estimate(
        area: BoundingBox,
        sources: List<MapSource>,
        maxZoom: Int = Int.MAX_VALUE,
    ): AppResult<MapEstimate> {
        val shared = limits.shared()
        val queries =
            sources.map {
                val maxBytes = minOf(it.policy.maxBytesPerRegion, shared.bytes)
                MapQuery(it, area, minOf(maxZoom, it.policy.maxZoomOffline), maxBytes)
            }
        val results = coroutineScope { queries.map { async { downloader.sizes(it) } }.awaitAll() }
        val sizes = results.mapNotNull { it.getOrNull() }
        return results.firstNotNullOfOrNull { it as? AppResult.Err }
            ?: AppResult.Ok(MapEstimate(area, queries.zip(sizes, ::MeasuredMap), shared))
    }
}

/** What the maps of an area take. It is measured once, so that the user can compare the details without waiting. */
public class MapEstimate internal constructor(
    private val area: BoundingBox,
    private val maps: List<MeasuredMap>,
    private val shared: MapLimit,
) {
    /** @param maxZoom of the most detailed map. The others go as far as their source allows. */
    public fun at(maxZoom: Int): MapPlan {
        val bytes = totalAt(maxZoom)
        return MapPlan(
            area = area,
            parts = maps.map { MapPart(it.query.source, it.zoomAt(maxZoom)) },
            bytes = bytes,
            isExact = maps.all { it.sizes.isExact },
            problem =
                when {
                    bytes != null -> null
                    maps.any { it.isOverPolicyAt(maxZoom) } -> AppError.MapAreaTooBig
                    else -> shared.error
                },
            // Beyond what the maps have, everything stays the same.
            bestZoom = (0..(maps.maxOfOrNull { it.zoomAt(maxZoom) } ?: 0)).lastOrNull { totalAt(it) != null },
        )
    }

    private fun totalAt(maxZoom: Int): Long? {
        val bytes = maps.map { it.bytesAt(maxZoom) }
        return if (null in bytes) null else bytes.filterNotNull().sum().takeIf { it <= shared.bytes }
    }
}

internal class MeasuredMap(
    val query: MapQuery,
    val sizes: MapSizes,
) {
    fun zoomAt(maxZoom: Int): Int = minOf(maxZoom, query.maxZoom)

    fun bytesAt(maxZoom: Int): Long? = sizes.byMaxZoom[zoomAt(maxZoom)]

    fun isOverPolicyAt(maxZoom: Int): Boolean =
        bytesAt(maxZoom) == null && query.maxBytes == query.source.policy.maxBytesPerRegion
}
