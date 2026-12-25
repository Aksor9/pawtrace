package org.pawtrace.core.domain.search

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.interval.IntervalKeeper
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.model.SubjectId

/** The end of a search: the user has the animal (UJ-05). */
public class FoundAnimals(
    private val collars: CollarControl,
    private val intervals: IntervalKeeper,
    private val alerts: AlertRepository,
    private val clock: Clock,
) {
    /**
     * Its collar goes back to its own pace, and its alerts are quiet. They end by themselves when the
     * positions say that everything is fine again.
     */
    public suspend fun markFound(id: SubjectId): AppResult<Unit> {
        val now = clock.now()
        val quiet =
            alerts.active
                .first()
                .filter { it.subjectId == id && it.acknowledgedAt == null }
                .map { alerts.acknowledge(it.id, now) }
        val restored = collars.collarOf(id).first()?.let { intervals.stopSearch(it) }
        return (quiet + restored).filterIsInstance<AppResult.Err>().firstOrNull() ?: AppResult.Ok(Unit)
    }
}
