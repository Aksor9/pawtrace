package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.UserLocation

/** What the activity of an outing is computed from. */
internal class OutingPoints(
    /** Of each one whose activity counts, although it has none. */
    val animals: Map<SubjectId, List<TrackPoint>>,
    val user: List<TrackPoint>,
) {
    companion object {
        suspend fun of(
            plan: ActivityPlan,
            fixes: List<PositionFix>,
            track: List<UserLocation>,
            terrain: Terrain,
        ): OutingPoints {
            val fixesOf = fixes.groupBy { it.subjectId }
            return OutingPoints(
                plan.animals.keys.associateWith { id ->
                    fixesOf[id].orEmpty().map { it.toTrackPoint(plan.global) }.over(terrain, plan.global)
                },
                track.map { it.toTrackPoint() }.over(terrain, plan.global),
            )
        }
    }
}
