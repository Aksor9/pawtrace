package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.ElevationSource
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.UserLocation
import kotlin.time.Instant

/** Where somebody was at a moment: an animal, or the user with their own track. */
public data class TrackPoint(
    public val time: Instant,
    public val position: LatLonE7,
    public val altitudeM: Double? = null,
    /** How far from there it could be, at least. */
    public val uncertaintyM: Double = 0.0,
    /** That of the ground there. `null` if no relief map knows it, or if nobody asked for it. */
    public val groundM: Double? = null,
) {
    internal companion object {
        /** By time. The rest only makes that the same points are always in the same order. */
        val ORDER: Comparator<TrackPoint> =
            compareBy(
                { it.time },
                { it.position.latE7 },
                { it.position.lonE7 },
                { it.altitudeM },
                { it.uncertaintyM },
            )
    }
}

/** With the height of the ground, if the settings do not say that the altitude of the GPS is better. */
internal suspend fun List<TrackPoint>.over(
    terrain: Terrain,
    settings: AppSettings,
): List<TrackPoint> =
    if (isEmpty() || settings[Defaults.STATS_ELEVATION_SOURCE] == ElevationSource.GPS) {
        this
    } else {
        zip(terrain.heightsM(map { it.position })) { point, heightM -> point.copy(groundM = heightM) }
    }

public fun UserLocation.toTrackPoint(): TrackPoint = TrackPoint(time, position, altitudeM, accuracyM ?: 0.0)

/** What the tracker does not say about its accuracy is not held against it, or many would have no route at all. */
public fun PositionFix.toTrackPoint(settings: AppSettings): TrackPoint {
    val radiusM =
        when (val uncertainty = PositionUncertainty.of(this, settings)) {
            is PositionUncertainty.Known -> uncertainty.radiusM
            is PositionUncertainty.Unknown -> uncertainty.atLeastM
        }
    return TrackPoint(fixTime, position, altitudeM?.toDouble(), radiusM)
}
