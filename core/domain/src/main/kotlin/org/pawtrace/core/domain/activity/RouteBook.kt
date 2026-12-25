package org.pawtrace.core.domain.activity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.median
import org.pawtrace.core.domain.freshness.FreshnessThresholds
import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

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
                val animals = points.animals.mapValues { (id, all) -> ActivityRoute.of(all, plan.rulesOf(id), period) }
                OutingRoutes(
                    animals,
                    ActivityRoute.of(points.user, plan.userRules, period),
                    period,
                    animals.mapValues { (id, route) -> plan.thresholdsOf(id, route) },
                )
            }

    /** The silences of an outing are long or short next to how often the collar was heard in it (REV-03). */
    private fun ActivityPlan.thresholdsOf(
        id: SubjectId,
        route: ActivityRoute,
    ): FreshnessThresholds {
        val own = settingsOf(id)
        val times = route.points.map { it.time }
        val isEnough = times.size >= global[Defaults.FRESH_OBSERVED_INTERVAL_FIXES]
        val observed = times.takeIf { isEnough }?.zipWithNext { from, to -> to - from }?.median()
        return FreshnessThresholds.of(observed ?: own.expectedIntervalSec.value.seconds, own, global)
    }
}

/** Where everybody went in an outing. */
public data class OutingRoutes(
    /** Without those that the user left out. */
    public val animals: Map<SubjectId, ActivityRoute> = emptyMap(),
    public val user: ActivityRoute = ActivityRoute(),
    /** That of the outing, until now if it goes on. `null` if nobody knows it. */
    public val period: ClosedRange<Instant>? = null,
    /** When a position was old, for each animal. */
    public val thresholds: Map<SubjectId, FreshnessThresholds> = emptyMap(),
) {
    /** Only what they did in a [part] of the outing. */
    public fun during(part: ClosedRange<Instant>): OutingRoutes =
        copy(animals = animals.mapValues { it.value.during(part) }, user = user.during(part))
}
