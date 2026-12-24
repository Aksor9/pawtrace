package org.pawtrace.core.domain.map

import kotlinx.serialization.Serializable
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind

/** What the user has chosen for a download, once there is an area. It can be kept while the app is not in use. */
@Serializable
public data class MapDraft(
    private val south: Int,
    private val west: Int,
    private val north: Int,
    private val east: Int,
    public val name: String,
    /** By their identifiers, or `null` until the user changes the one that the app proposes. */
    private val sources: Set<String>? = null,
    private val maxZoom: Int? = null,
) {
    public constructor(area: BoundingBox, name: String) :
        this(area.southWest.latE7, area.southWest.lonE7, area.northEast.latE7, area.northEast.lonE7, name)

    public val area: BoundingBox
        get() = BoundingBox(LatLonE7(south, west), LatLonE7(north, east))

    /** Those of [all] that the user wants. */
    public fun chosenFrom(all: List<MapSource>): List<MapSource> =
        if (sources == null) listOfNotNull(all.forEveryone) else all.filter { it.id.value in sources }

    /** Adds the source [id], or takes it out if it was there. */
    public fun toggle(
        id: MapSourceId,
        all: List<MapSource>,
    ): MapDraft {
        val chosen = chosenFrom(all).map { it.id.value }.toSet()
        return copy(sources = if (id.value in chosen) chosen - id.value else chosen + id.value)
    }

    /** How much detail the user wants, among what the chosen sources allow. */
    public fun zoomFrom(
        all: List<MapSource>,
        settings: AppSettings,
    ): Int = (maxZoom ?: settings[Defaults.MAPS_DEFAULT_MAX_ZOOM]).coerceIn(zoomsFrom(all))

    /** From a map that is only good to find a place, to all that some of the chosen sources have. */
    public fun zoomsFrom(all: List<MapSource>): IntRange {
        val first = Defaults.MAPS_OVERVIEW_ZOOM.range.first
        val best = chosenFrom(all).maxOfOrNull { it.policy.maxZoomOffline } ?: Defaults.MAPS_DEFAULT_MAX_ZOOM.default
        return first..maxOf(first, best)
    }

    public fun withZoom(maxZoom: Int): MapDraft = copy(maxZoom = maxZoom)
}

/** The first base map that can be downloaded without asking anybody. */
public val List<MapSource>.forEveryone: MapSource?
    get() = find { it.kind == MapSourceKind.VECTOR && it.policy.offlineAllowed && !it.policy.requiresApiKey }
