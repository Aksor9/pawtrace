package org.pawtrace.core.domain.activity

import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.domain.repository.ActivityRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.model.Outing

/**
 * Computes the activity of the outings that do not have it: when they end, when the user changes them, when they
 * come in a backup and when another version of the app has a better algorithm (SDD §10.6).
 */
public class ActivityKeeper(
    private val activities: ActivityRepository,
    private val positions: PositionRepository,
    private val track: UserTrackRepository,
    private val subjects: SubjectRepository,
    private val terrain: Terrain,
    private val settings: SettingsRepository,
    private val logger: Logger,
) {
    /** Until it is cancelled. What it does not finish waits for the next time. */
    public suspend fun run(): Unit =
        activities.pending().conflate().collect { all ->
            all.forEach { pending ->
                val result = activities.save(pending, activityOf(pending.outing))
                if (result is AppResult.Err) {
                    logger.log(LogLevel.WARN, TAG, "Could not store the activity of an outing: ${result.error.code}")
                }
            }
        }

    private suspend fun activityOf(outing: Outing): OutingActivity {
        val plan =
            ActivityPlan.of(outing, subjects.subjects.first(), subjects.species.first(), settings.settings.first())
        val period = outing.periodAt(outing.endedAt ?: outing.startedAt)
        val way =
            track
                .ofOuting(outing.id)
                .first()
                .map { it.toTrackPoint() }
                .over(terrain, plan.global)
        val path = UserPath(plan.userRules).apply { way.forEach(::add) }
        val fixes = positions.ofOuting(outing.id).first().groupBy { it.subjectId }
        val animals =
            plan.animals.keys.associateWith { id ->
                val points = fixes[id].orEmpty().map { it.toTrackPoint(plan.global) }.over(terrain, plan.global)
                ActivityStats.of(points, path, plan.rulesOf(id), period)
            }
        return OutingActivity(animals, ActivityStats.of(way, user = null, plan.userRules, period))
    }

    private companion object {
        const val TAG = "activity"
    }
}
