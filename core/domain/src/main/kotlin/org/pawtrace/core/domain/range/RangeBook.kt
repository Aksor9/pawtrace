package org.pawtrace.core.domain.range

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.pawtrace.core.domain.activity.ActivityPlan
import org.pawtrace.core.domain.activity.ActivityRules
import org.pawtrace.core.domain.activity.UserPath
import org.pawtrace.core.domain.activity.toTrackPoint
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.domain.search.levelOf
import org.pawtrace.core.domain.search.strengthDbm
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource

/**
 * The range test (RF-DIA-03). It needs no mode of its own: every outing stores how each position was heard and where
 * the user was, and the user carries the node that hears.
 */
public class RangeBook(
    private val outings: OutingRepository,
    private val positions: PositionRepository,
    private val track: UserTrackRepository,
    private val subjects: SubjectRepository,
    private val settings: SettingsRepository,
) {
    /**
     * It changes while the outing is active.
     *
     * @param id `null` for the last one.
     * @return `null` without the outing.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    public fun report(id: OutingId?): Flow<RangeReport?> {
        val outing =
            outings.outings.map { all ->
                val one = if (id == null) all.maxByOrNull { it.startedAt } else all.find { it.id == id }
                // What the user left out of the activity was heard all the same.
                one?.copy(cut = OutingCut())
            }
        return ActivityPlan
            .of(outing.distinctUntilChanged(), subjects, settings)
            .flatMapLatest { plan -> if (plan == null) flowOf(null) else follow(plan) }
            .conflate()
    }

    private fun follow(plan: ActivityPlan): Flow<RangeReport> =
        combine(positions.ofOuting(plan.outing.id), track.ofOuting(plan.outing.id), ::Pair)
            .conflate()
            .map { (fixes, places) ->
                val path = UserPath(plan.userRules).apply { places.forEach { add(it.toTrackPoint()) } }
                val fixesOf = fixes.filter { it.source != PositionSource.NODEDB }.groupBy { it.subjectId }
                RangeReport(
                    plan.outing,
                    plan.animals.keys.associateWith { id ->
                        testOf(fixesOf[id].orEmpty(), path, plan.rulesOf(id), plan.global)
                    },
                )
            }

    private fun testOf(
        fixes: List<PositionFix>,
        path: UserPath,
        rules: ActivityRules,
        settings: AppSettings,
    ): RangeTest {
        // A wrong position far away would be the record of the test.
        val filter = rules.filter()
        val good = fixes.filter { filter.accepts(it.toTrackPoint(settings)) }
        val (repeated, others) = good.partition { (it.reception.hopsAway ?: 0) > 0 }
        val heard =
            others
                // The collar was somewhere else when it was heard.
                .filter { it.rxTime - it.fixTime <= rules.longestStep(median = null) }
                .mapNotNull { it.heardFrom(path, settings) }
        return RangeTest(heard, repeated.size, fixes.size - repeated.size - heard.size)
    }

    private fun PositionFix.heardFrom(
        path: UserPath,
        settings: AppSettings,
    ): HeardAt? {
        val strength = reception.strengthDbm.takeIf { reception.hopsAway == 0 }
        val user = path.positionAt(rxTime)
        if (strength == null || user == null) return null
        return HeardAt(
            time = rxTime,
            collar = position,
            user = user,
            distanceM = Geodesy.distanceM(user, position),
            rssi = checkNotNull(reception.rssi) { "The strength comes from it" },
            snr = reception.snr,
            level = levelOf(strength, settings),
        )
    }
}
