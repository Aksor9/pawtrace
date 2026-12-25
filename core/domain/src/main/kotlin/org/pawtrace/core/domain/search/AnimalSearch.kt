package org.pawtrace.core.domain.search

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.command.CollarControls
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** One animal, as the user who goes after it needs to see it. */
public data class AnimalSight(
    public val status: SubjectStatus,
    public val user: UserWhereabouts,
    public val now: Instant,
    /** Where it has been lately, oldest first. */
    public val track: List<LatLonE7> = emptyList(),
    /** `null` if it wears no collar. */
    public val controls: CollarControls? = null,
) {
    /** From the user to its last position. */
    public val distanceM: Double? get() = measure(Geodesy::distanceM)

    /** From the user, clockwise from the true north. */
    public val bearingDeg: Double? get() = measure(Geodesy::initialBearingDeg)

    private fun measure(how: (from: LatLonE7, to: LatLonE7) -> Double?): Double? {
        val here = user.place?.location?.position
        val there = status.position?.fix?.position
        return if (here == null || there == null) null else how(here, there)
    }
}

/** Joins what the app knows about an animal for the screens that are only about it (SDD §14.2). */
public class AnimalSearch(
    private val monitor: SubjectStatusMonitor,
    private val tracks: SubjectTracks,
    private val locator: UserLocator,
    private val collars: CollarControl,
    private val clock: Clock,
) {
    /**
     * `null` if the animal does not exist or is archived.
     *
     * @param use how good the position of the user has to be.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    public fun sight(
        id: SubjectId,
        use: LocationUse,
    ): Flow<AnimalSight?> {
        val controls = collars.collarOf(id).flatMapLatest { if (it == null) flowOf(null) else collars.controls(it) }
        return combine(
            monitor.statuses.map { all -> all.find { it.subject.id == id } },
            locator.whereabouts(use),
            tracks.of(id),
            controls,
        ) { status, user, track, controls ->
            status?.let { AnimalSight(it, user, clock.now(), track, controls) }
        }
    }
}
