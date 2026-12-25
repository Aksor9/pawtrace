package org.pawtrace.core.domain.activity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId

/** Where everybody went in each outing (RF-EST-06). */
public class RouteBook(
    private val outings: OutingRepository,
    private val positions: PositionRepository,
    private val track: UserTrackRepository,
    private val subjects: SubjectRepository,
    private val terrain: Terrain,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /** It changes while the outing is active. `null` if it does not exist. */
    @OptIn(ExperimentalCoroutinesApi::class)
    public fun routes(id: OutingId): Flow<OutingRoutes?> =
        ActivityPlan
            .of(outings.outings.map { all -> all.find { it.id == id } }, subjects, settings)
            .flatMapLatest { plan -> if (plan == null) flowOf(null) else follow(plan) }
            .conflate()

    private fun follow(plan: ActivityPlan): Flow<OutingRoutes> =
        combine(positions.ofOuting(plan.outing.id), track.ofOuting(plan.outing.id), ::Pair)
            .conflate()
            .map { (fixes, places) ->
                val period = plan.outing.periodAt(plan.outing.endedAt ?: clock.now())
                val points = OutingPoints.of(plan, fixes, places, terrain)
                OutingRoutes(
                    points.animals.mapValues { (id, all) -> ActivityRoute.of(all, plan.rulesOf(id), period) },
                    ActivityRoute.of(points.user, plan.userRules, period),
                )
            }
}

/** Where everybody went in an outing. */
public data class OutingRoutes(
    /** Without those that the user left out. */
    public val animals: Map<SubjectId, ActivityRoute> = emptyMap(),
    public val user: ActivityRoute = ActivityRoute(),
)
