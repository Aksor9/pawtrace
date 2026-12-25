package org.pawtrace.core.domain.outing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.activity.LiveActivity
import org.pawtrace.core.domain.activity.OutingActivity
import org.pawtrace.core.domain.repository.ActivityRepository
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.TrackingGap
import kotlin.time.Duration
import kotlin.time.Instant

/** Tells what happened in each outing, from what is stored. */
public class OutingJournal(
    private val outings: OutingRepository,
    private val subjects: SubjectRepository,
    private val activities: ActivityRepository,
    private val live: LiveActivity,
    private val alerts: AlertRepository,
    private val clock: Clock,
) {
    /** It changes while the outing is active. `null` if it does not exist. */
    @OptIn(ExperimentalCoroutinesApi::class)
    public fun summary(id: OutingId): Flow<OutingSummary?> {
        val outing = outings.outings.map { all -> all.find { it.id == id } }.distinctUntilChanged()
        val activity =
            outing.map { it?.isActive == true }.distinctUntilChanged().flatMapLatest { isActive ->
                if (isActive) live.activity else activities.ofOuting(id)
            }
        val notes = combine(outings.gaps(id), alertsOf(id), ::Notes)
        return combine(outing, activity, notes, subjects.subjects) { outing, activity, notes, animals ->
            outing?.let { summarize(it, activity, notes, animals.sortedBy { animal -> animal.name }) }
        }.distinctUntilChanged().conflate()
    }

    private fun alertsOf(id: OutingId): Flow<List<AlertEvent>> =
        alerts.events
            .map { all -> all.filter { it.outingId == id }.sortedBy { it.triggeredAt } }
            .distinctUntilChanged()

    private fun summarize(
        outing: Outing,
        activity: OutingActivity?,
        notes: Notes,
        animals: List<Subject>,
    ): OutingSummary {
        val end = outing.endedAt ?: maxOf(clock.now(), outing.startedAt)
        return OutingSummary(
            outing = outing,
            duration = end - outing.startedAt,
            // Also the archived ones, because they were there.
            animals =
                animals.filter { it.id in outing.subjects }.map { subject ->
                    AnimalSummary(subject, activity?.animals?.get(subject.id), subject.id in outing.cut.subjects)
                },
            user = activity?.user,
            alerts = notes.alerts.map { alert -> OutingAlert(alert, animals.find { it.id == alert.subjectId }?.name) },
            interruption = notes.gaps.fold(Duration.ZERO) { sum, gap -> sum + gap.lengthUntil(end) },
        )
    }

    private fun TrackingGap.lengthUntil(end: Instant) = ((endedAt ?: end) - startedAt).coerceAtLeast(Duration.ZERO)

    private class Notes(
        val gaps: List<TrackingGap>,
        val alerts: List<AlertEvent>,
    )
}
