package org.pawtrace.core.mapui.style

import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.content.NodeMarker
import org.pawtrace.core.mapui.content.PlaceMarker
import org.pawtrace.core.mapui.content.ZoneArea
import org.pawtrace.core.mapui.marker.MapImage
import org.pawtrace.core.mapui.style.GeoJson.collection
import org.pawtrace.core.mapui.style.GeoJson.coordinates
import org.pawtrace.core.mapui.style.GeoJson.feature
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7

/** What the user has drawn, and the nodes of others. */
internal object PlacesGeoJson {
    /** @param corners of the one that the user is drawing now. */
    fun zones(
        zones: List<ZoneArea>,
        corners: List<LatLonE7>,
    ): String {
        val areas = zones.map { feature("Polygon", it.shape.rings().map(::closed), emptyMap()) }
        val names = zones.map { feature("Point", coordinates(it.shape.top()), mapOf("name" to it.nameImage())) }
        // Until there are three corners there is no area, but there is a line.
        val draft = if (corners.size == 2) listOf(line(corners)) else emptyList()
        val points = corners.map { feature("Point", coordinates(it), mapOf("corner" to true)) }
        return collection(areas + names + draft + points)
    }

    fun places(places: List<PlaceMarker>): String =
        collection(
            places.map {
                val images = mapOf("image" to MapImage.OfPlace(it.iconKey).id, "name" to MapImage.OfName(it.name).id)
                feature("Point", coordinates(it.position), images)
            },
        )

    fun nodes(nodes: List<NodeMarker>): String =
        collection(
            nodes.map {
                val texts = mapOf("name" to MapImage.OfName(it.name).id, "age" to it.age)
                feature("Point", coordinates(it.position), texts)
            },
        )

    private fun ZoneArea.nameImage() = MapImage.OfName(name).id

    private fun line(corners: List<LatLonE7>) = feature("LineString", corners.map(::coordinates), emptyMap())

    private fun Geofence.Shape.rings(): List<List<LatLonE7>> =
        when (this) {
            is Geofence.Shape.Circle -> listOf(GeoJson.circle(center, radiusM))
            is Geofence.Shape.Polygon -> listOf(outer) + holes
        }

    /** The name goes over the zone and not in the middle, where the animals are. */
    private fun Geofence.Shape.top(): LatLonE7 =
        when (this) {
            is Geofence.Shape.Circle -> Geodesy.destination(center, bearingDeg = 0.0, radiusM)
            is Geofence.Shape.Polygon -> outer.maxBy { it.latE7 }
        }

    /** The last point repeats the first one, as GeoJSON asks. */
    private fun closed(ring: List<LatLonE7>) = (ring + ring.first()).map(::coordinates)
}
