package org.pawtrace.feature.map

import org.pawtrace.core.designsystem.testing.SearchSamples
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.tracking.Battery
import org.pawtrace.core.domain.tracking.LastPosition
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.TrackerStatus
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.model.UserMarker
import org.pawtrace.core.testing.contract.Samples
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

internal fun item(
    name: String,
    freshness: Freshness,
    age: Duration? = null,
    distanceM: Double? = null,
    bearingDeg: Double? = null,
    battery: Battery? = null,
    color: Long = 0xFFE0_7A5F,
    uncertainty: PositionUncertainty = PositionUncertainty.Known(12.0),
): SubjectItem {
    val subject = Samples.subject(name).copy(color = ColorArgb(color), iconKey = "initial")
    val position = age?.let { LastPosition(Samples.fix(0, subject = subject.id), it, uncertainty) }
    return SubjectItem(SubjectStatus(subject, freshness, position, battery), distanceM, bearingDeg)
}

internal val Luna = item("Luna", Freshness.LIVE, 12.seconds, 240.0, 40.0, Battery(86, isLow = false))
internal val Kira =
    item(
        "Kira",
        Freshness.STALE,
        8.minutes,
        1_350.0,
        250.0,
        Battery(14, isLow = true),
        0xFF3D_5A80,
        PositionUncertainty.Unknown(),
    )
internal val Thor = item("Thor", Freshness.NO_DATA, color = 0xFFF2_CC8F)

/** Of the whole world, so that any camera sees it. */
internal val offlineMap =
    OfflineRegion(
        id = RegionId("world"),
        sourceId = MapSourceId("basemap"),
        look = MapLook(MapSourceKind.VECTOR, "© OpenStreetMap contributors, Protomaps"),
        name = "World",
        bounds = BoundingBox(LatLonE7.ofDegrees(-80.0, -180.0), LatLonE7.ofDegrees(80.0, 180.0)),
        minZoom = 0,
        maxZoom = 6,
        status = RegionStatus.COMPLETED,
        filePath = "/maps/world.pmtiles",
    )

internal val farm = Geofence(GeofenceId("farm"), "Farm", Geofence.Shape.Circle(Samples.PLACE, radiusM = 200.0))
internal val car = UserMarker(MarkerId("car"), "Red van", "car", LatLonE7.ofDegrees(42.65, -0.03))

/** While the user looks for them. */
internal val Searched =
    SubjectsState.Ready(
        listOf(
            Luna.copy(status = Luna.status.searchedWith(IntervalStatus.CONFIRMED)),
            Kira.copy(status = Kira.status.searchedWith(IntervalStatus.PENDING)),
            Thor,
        ),
    )

internal fun SubjectStatus.searchedWith(status: IntervalStatus) =
    copy(intervals = SearchSamples.search(status), searchLeft = SearchSamples.left, tracker = TrackerStatus())
