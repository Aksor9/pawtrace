package org.pawtrace.core.model

/** A fixed area, for alerts on entering or leaving it. */
public data class Geofence(
    public val id: GeofenceId,
    public val name: String,
    public val shape: Shape,
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
    }

    public sealed interface Shape {
        public data class Circle(
            public val center: LatLonE7,
            public val radiusM: Double,
        ) : Shape {
            init {
                require(radiusM > 0.0 && radiusM.isFinite()) { "Radius must be positive" }
            }
        }

        /** Rings are not closed: the last vertex joins the first one. */
        public data class Polygon(
            public val outer: List<LatLonE7>,
            public val holes: List<List<LatLonE7>> = emptyList(),
        ) : Shape {
            init {
                require((holes + listOf(outer)).all { it.size >= MIN_CORNERS }) { "A ring needs three vertices" }
            }

            public companion object {
                public const val MIN_CORNERS: Int = 3
            }
        }
    }
}

/** A point that the user marks: the car, a meeting point, a shelter. */
public data class UserMarker(
    public val id: MarkerId,
    public val name: String,
    public val iconKey: String,
    public val position: LatLonE7,
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
        require(iconKey.isNotBlank()) { "Blank icon" }
    }
}
