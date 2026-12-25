package org.pawtrace.feature.outings.replay

import org.pawtrace.core.domain.activity.OutingRoutes
import org.pawtrace.core.domain.activity.Replay
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.outings.route.OutingMap
import kotlin.time.Instant

/** What the user wants to see of an outing, ready to look at any moment of it. */
internal class ReplayScene private constructor(
    private val whole: ClosedRange<Instant>,
    val part: ClosedRange<Instant>,
    private val animals: List<Subject>,
    private val drawn: OutingRoutes,
    private val replay: Replay,
    private val regions: List<OfflineRegion>,
) {
    fun at(moment: Instant): ReplayUiState.Content {
        val inside = moment.coerceIn(part)
        val places = replay.placesAt(inside)
        val user = replay.userAt(inside)
        return ReplayUiState.Content(
            animals =
                animals.map { subject ->
                    val place = places[subject.id]
                    val fromUserM = place?.let { user?.distanceTo(it.point.position) }
                    ReplayAnimal(subject, isShown = subject.id in drawn.animals, place, fromUserM)
                },
            routes = drawn,
            user = user,
            whole = whole,
            part = part,
            moment = inside,
            regions = regions,
        )
    }

    private fun LatLonE7.distanceTo(other: LatLonE7) = Geodesy.distanceM(this, other)

    companion object {
        /** `null` without an outing. */
        fun of(
            map: OutingMap,
            subjects: List<Subject>,
            hidden: Set<SubjectId>,
            part: ClosedRange<Instant>?,
        ): ReplayScene? {
            val routes = map.routes
            val whole = routes?.period ?: return null
            val seen = part ?: whole
            val animals = subjects.filter { it.id in routes.animals }.sortedBy { it.name }
            val shown = routes.copy(animals = routes.animals - hidden)
            // Before the part starts there are positions that the user could see when it did.
            return ReplayScene(whole, seen, animals, shown.during(seen), Replay(routes), map.regions)
        }
    }
}
