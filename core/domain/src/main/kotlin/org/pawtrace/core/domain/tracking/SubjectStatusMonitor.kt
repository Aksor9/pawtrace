package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.freshness.FreshnessCalculator
import org.pawtrace.core.domain.freshness.FreshnessThresholds
import org.pawtrace.core.domain.freshness.FreshnessTicker
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** Joins what is stored about each animal into its current [SubjectStatus]. */
public class SubjectStatusMonitor(
    subjects: SubjectRepository,
    nodes: NodeRepository,
    positions: PositionRepository,
    private val alerts: AlertRepository,
    settings: SettingsRepository,
    private val clock: Clock,
) {
    /**
     * The animals that are not archived, sorted by name. It emits when something changes and at every
     * `fresh.tickSec`, because positions get old even if nothing arrives.
     */
    public val statuses: Flow<List<SubjectStatus>> =
        combine(
            AnimalRecords(subjects, nodes, positions, settings).all,
            lost(),
            settings.settings,
            FreshnessTicker(clock, settings.settings).ticks,
        ) { animals, lost, global, _ ->
            // The time of the tick could be earlier than that of a position that has just arrived.
            val now = clock.now()
            animals.map { it.status(isLost = it.subject.id in lost, global, now) }
        }.conflate()

    /** Those with a critical alert. A warning is not enough (REV-06). */
    private fun lost(): Flow<Set<SubjectId>> =
        alerts.active
            .map { active ->
                active
                    .filter { it.severity == Severity.CRITICAL && it.isAboutPlace }
                    .mapNotNull { it.subjectId }
                    .toSet()
            }.distinctUntilChanged()

    /** The user can make any rule critical, and a dog with little battery is not lost. */
    private val AlertEvent.isAboutPlace: Boolean
        get() = details !is AlertDetails.BatteryLevel && details !is AlertDetails.Pace

    private fun AnimalRecord.status(
        isLost: Boolean,
        global: AppSettings,
        now: Instant,
    ): SubjectStatus {
        val own = own(global)
        val thresholds = FreshnessThresholds.of(pace(global).interval, own, global)
        return SubjectStatus(
            subject = subject,
            freshness = FreshnessCalculator.compute(latest, thresholds, now, isLost),
            position =
                latest?.let {
                    LastPosition(it, FreshnessCalculator.age(it, now), PositionUncertainty.of(it, global))
                },
            battery = tracker?.batteryPct?.let { Battery(it, isLow = it <= own.lowBatteryPct.value) },
            isTrackerSuspect = isTrackerSuspect,
        )
    }
}
