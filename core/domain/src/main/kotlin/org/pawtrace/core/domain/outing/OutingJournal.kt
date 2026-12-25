package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.asPercentOf
import org.pawtrace.core.domain.activity.Route
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.TrackingGap
import kotlin.time.Duration
import kotlin.time.Instant

/** Tells what happened in each outing, from what is stored. */
public class OutingJournal(
    private val outings: OutingRepository,
    private val subjects: SubjectRepository,
    private val positions: PositionRepository,
    private val alerts: AlertRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /** It changes while the outing is active. `null` if it does not exist. */
    public fun summary(id: OutingId): Flow<OutingSummary?> {
        val outing = outings.outings.map { all -> all.find { it.id == id } }.distinctUntilChanged()
        val notes = combine(outings.farthest(id), outings.gaps(id), alertsOf(id), ::Notes)
        val animals = combine(subjects.subjects, subjects.species, ::Animals)
        return combine(outing, positions.ofOuting(id), notes, animals, settings.settings) {
            outing,
            fixes,
            notes,
            animals,
            global,
            ->
            outing?.let { summarize(it, fixes, notes, animals, global) }
        }.conflate()
    }

    private fun alertsOf(id: OutingId): Flow<List<AlertEvent>> =
        alerts.events
            .map { all -> all.filter { it.outingId == id }.sortedBy { it.triggeredAt } }
            .distinctUntilChanged()

    private fun summarize(
        outing: Outing,
        fixes: List<PositionFix>,
        notes: Notes,
        animals: Animals,
        global: AppSettings,
    ): OutingSummary {
        val end = outing.endedAt ?: maxOf(clock.now(), outing.startedAt)
        val duration = end - outing.startedAt
        val own = fixes.groupBy { it.subjectId }
        return OutingSummary(
            outing = outing,
            duration = duration,
            animals =
                animals.all.filter { it.id in outing.subjects }.map { subject ->
                    val route = Route.of(own[subject.id].orEmpty(), animals.settingsOf(subject, global), global)
                    val coveragePct = route.followed.asPercentOf(duration)
                    AnimalSummary(subject, route, notes.farthest[subject.id], coveragePct)
                },
            alerts =
                notes.alerts.map { alert ->
                    OutingAlert(alert, animals.all.find { it.id == alert.subjectId }?.name)
                },
            interruption = notes.gaps.fold(Duration.ZERO) { sum, gap -> sum + gap.lengthUntil(end) },
        )
    }

    private fun TrackingGap.lengthUntil(end: Instant) = ((endedAt ?: end) - startedAt).coerceAtLeast(Duration.ZERO)

    private class Notes(
        val farthest: Map<SubjectId, Double>,
        val gaps: List<TrackingGap>,
        val alerts: List<AlertEvent>,
    )

    private class Animals(
        subjects: List<Subject>,
        species: List<Species>,
    ) {
        /** Also the archived ones, because they were there. */
        val all = subjects.sortedBy { it.name }
        private val speciesById = species.associateBy { it.id }

        fun settingsOf(
            subject: Subject,
            global: AppSettings,
        ) = EffectiveSubjectSettings(subject.overrides, speciesById[subject.speciesId], global)
    }
}
