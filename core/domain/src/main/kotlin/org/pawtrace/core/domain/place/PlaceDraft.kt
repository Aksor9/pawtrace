package org.pawtrace.core.domain.place

import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.UserMarker

/** What the user has written about a place of the map, complete or not. Where it is, the map says it. */
public sealed interface PlaceDraft {
    /** Blank for one that the app proposes. */
    public val name: String
}

public data class MarkerDraft(
    override val name: String = "",
    public val iconKey: String,
) : PlaceDraft {
    public fun toMarker(
        id: MarkerId,
        position: LatLonE7,
        proposal: String,
    ): UserMarker = UserMarker(id, name.trim().ifEmpty { proposal }, iconKey, position)

    public companion object {
        public fun of(marker: UserMarker): MarkerDraft = MarkerDraft(marker.name, marker.iconKey)
    }
}

public enum class ZoneKind { CIRCLE, POLYGON }

/** The centre of a circle is that of the map. */
public data class ZoneDraft(
    override val name: String = "",
    public val kind: ZoneKind = ZoneKind.CIRCLE,
    public val radiusM: Int,
    /** Of the polygon, in the order in which they are joined. */
    public val corners: List<LatLonE7> = emptyList(),
) : PlaceDraft {
    /** What stops it from being saved, or nothing. */
    public val problem: ZoneProblem?
        get() =
            when (kind) {
                ZoneKind.CIRCLE -> ZoneProblem.WRONG_RADIUS.takeIf { !Defaults.ALERT_ZONE_RADIUS_M.accepts(radiusM) }
                ZoneKind.POLYGON -> ZoneProblem.FEW_CORNERS.takeIf { corners.distinct().size < MIN_CORNERS }
            }

    /** What is drawn now, or `null` if it is not a zone yet. */
    public fun shapeAt(center: LatLonE7): Geofence.Shape? =
        when {
            problem != null -> null
            kind == ZoneKind.CIRCLE -> Geofence.Shape.Circle(center, radiusM.toDouble())
            else -> Geofence.Shape.Polygon(corners)
        }

    /**
     * The zone, or `null` while there is a [problem].
     *
     * @param old what the user has not changed stays as it was, holes included.
     * @param proposal a name for the one that has none.
     */
    public fun toGeofence(
        id: GeofenceId,
        center: LatLonE7,
        proposal: String,
        old: Geofence? = null,
    ): Geofence? {
        val shape = shapeAt(center)
        val before = old?.shape as? Geofence.Shape.Polygon
        val isSame = shape is Geofence.Shape.Polygon && shape.outer == before?.outer
        return shape?.let { Geofence(id, name.trim().ifEmpty { proposal }, if (isSame) before else it) }
    }

    /** From the crosshair of the map. Twice in the same place is one. */
    public fun withCorner(position: LatLonE7): ZoneDraft =
        if (position == corners.lastOrNull()) this else copy(corners = corners + position)

    public fun withoutLastCorner(): ZoneDraft = copy(corners = corners.dropLast(1))

    public companion object {
        private const val MIN_CORNERS = Geofence.Shape.Polygon.MIN_CORNERS

        /** @param usualRadiusM of a new circle. */
        public fun of(
            geofence: Geofence,
            usualRadiusM: Int,
        ): ZoneDraft =
            when (val shape = geofence.shape) {
                is Geofence.Shape.Circle -> {
                    ZoneDraft(geofence.name, ZoneKind.CIRCLE, shape.radiusM.toInt())
                }

                is Geofence.Shape.Polygon -> {
                    ZoneDraft(geofence.name, ZoneKind.POLYGON, usualRadiusM, shape.outer)
                }
            }
    }
}

public enum class ZoneProblem {
    /** Outside what its setting accepts. */
    WRONG_RADIUS,

    /** A polygon needs three. */
    FEW_CORNERS,
}
