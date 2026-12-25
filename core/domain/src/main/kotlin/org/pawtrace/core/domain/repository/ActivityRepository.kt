package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.activity.AnimalOuting
import org.pawtrace.core.domain.activity.OutingActivity
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId

/**
 * What was computed about the finished outings. It can always be computed again from the positions, so an outing
 * loses it when what it depends on changes.
 */
public interface ActivityRepository {
    /** `null` until someone computes it. */
    public fun ofOuting(id: OutingId): Flow<OutingActivity?>

    /** What an animal did in each outing, newest first, as far as somebody has computed it. */
    public fun ofSubject(id: SubjectId): Flow<List<AnimalOuting>>

    /** The finished outings without an activity of this [version] of the algorithm, newest first. */
    public fun pending(version: Int = ActivityStats.ALGORITHM_VERSION): Flow<List<PendingActivity>>

    /**
     * Takes the place of the one that the outing had. Fails with [AppError.NotFound] if what the activity depends
     * on has changed since the outing was [pending], or if the outing does not exist any more.
     */
    public suspend fun save(
        pending: PendingActivity,
        activity: OutingActivity,
        version: Int = ActivityStats.ALGORITHM_VERSION,
    ): AppResult<Unit>
}

/** A finished outing whose activity nobody has computed. */
public data class PendingActivity(
    public val outing: Outing,
    /** Another one after each change of what the activity depends on. */
    public val revision: Long = 0,
)
