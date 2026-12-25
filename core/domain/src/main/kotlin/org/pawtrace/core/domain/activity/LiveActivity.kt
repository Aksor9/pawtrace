package org.pawtrace.core.domain.activity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transform
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.UserLocation
import kotlin.time.Instant

/** What everybody has done until now in the outing in progress (RF-EST-05). */
public class LiveActivity(
    private val outings: OutingRepository,
    private val positions: PositionRepository,
    private val track: UserTrackRepository,
    private val subjects: SubjectRepository,
    private val terrain: Terrain,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /** It changes with each position. `null` without an outing in progress. */
    @OptIn(ExperimentalCoroutinesApi::class)
    public val activity: Flow<OutingActivity?>
        get() =
            combine(outings.active, subjects.subjects, subjects.species, settings.settings) {
                outing,
                subjects,
                species,
                global,
                ->
                outing?.let { ActivityPlan.of(it, subjects, species, global) }
            }.distinctUntilChanged()
                .flatMapLatest { plan -> if (plan == null) flowOf(null) else follow(plan) }
                .conflate()

    private fun follow(plan: ActivityPlan): Flow<OutingActivity> =
        flow {
            val meter = OutingMeter(plan, terrain)
            val news =
                merge(
                    positions.arrivals(plan.outing.id).map { fixes -> suspend { meter.addFixes(fixes) } },
                    track.arrivals(plan.outing.id).map { places -> suspend { meter.addPlaces(places) } },
                )
            // One after another, although the two come from different queries.
            emitAll(
                news.transform { add ->
                    add()
                    if (meter.hasReadAll) emit(meter.activityAt(clock.now()))
                },
            )
        }
}

private class OutingMeter(
    private val plan: ActivityPlan,
    private val terrain: Terrain,
) {
    private val start = plan.outing.periodAt(plan.outing.startedAt).start
    private val path = UserPath(plan.userRules)
    private val user = ActivityAccumulator(plan.userRules, user = null, start)
    private val animals = plan.animals.keys.associateWith { ActivityAccumulator(plan.rulesOf(it), path, start) }
    private var hasReadFixes = false
    private var hasReadPlaces = false

    /** It knows all that was stored before, so it does not say that somebody has not walked yet. */
    val hasReadAll: Boolean get() = hasReadFixes && hasReadPlaces

    suspend fun addFixes(fixes: List<PositionFix>) {
        val points = fixes.map { it.toTrackPoint(plan.global) }.over(terrain, plan.global)
        fixes.zip(points).forEach { (fix, point) -> animals[fix.subjectId]?.add(point) }
        hasReadFixes = true
    }

    suspend fun addPlaces(places: List<UserLocation>) {
        places.map { it.toTrackPoint() }.over(terrain, plan.global).forEach {
            path.add(it)
            user.add(it)
        }
        hasReadPlaces = true
    }

    fun activityAt(now: Instant): OutingActivity {
        val end = plan.outing.periodAt(now).endInclusive
        return OutingActivity(animals.mapValues { (_, one) -> one.stats(end) }, user.stats(end))
    }
}
