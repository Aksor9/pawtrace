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
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** An animal now, with what its status was computed from. */
internal data class WatchedAnimal(
    val record: AnimalRecord,
    val status: SubjectStatus,
    val thresholds: FreshnessThresholds,
)

/** Joins what is stored about each animal into its current [SubjectStatus]. */
public class SubjectStatusMonitor(
    animals: AnimalRecords,
    private val alerts: AlertRepository,
    settings: SettingsRepository,
    private val clock: Clock,
) {
    internal val watched: Flow<List<WatchedAnimal>> =
        combine(
            animals.all,
            lost(),
            settings.settings,
            FreshnessTicker(clock, settings.settings).ticks,
        ) { animals, lost, global, _ ->
            // The time of the tick could be earlier than that of a position that has just arrived.
            val now = clock.now()
            animals.map { it.watch(isLost = it.subject.id in lost, global, now) }
        }.conflate()

    /**
     * The animals that are not archived, sorted by name. It emits when something changes and at every
     * `fresh.tickSec`, because positions get old even if nothing arrives.
     */
    public val statuses: Flow<List<SubjectStatus>> = watched.map { all -> all.map { it.status } }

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

    private fun AnimalRecord.watch(
        isLost: Boolean,
        global: AppSettings,
        now: Instant,
    ): WatchedAnimal {
        val thresholds = FreshnessThresholds.of(pace(global).interval, own(global), global)
        return WatchedAnimal(this, status(isLost, thresholds, global, now), thresholds)
    }

    private fun AnimalRecord.status(
        isLost: Boolean,
        thresholds: FreshnessThresholds,
        global: AppSettings,
        now: Instant,
    ): SubjectStatus {
        fun freshnessOf(fix: PositionFix?) = FreshnessCalculator.compute(fix, thresholds, now, isLost)

        fun PositionFix.withAge() =
            LastPosition(this, FreshnessCalculator.age(this, now), PositionUncertainty.of(this, global))
        val validFix = recent.firstOrNull { PositionUncertainty.of(it, global).isAcceptable(global) }
        return SubjectStatus(
            subject = subject,
            freshness = freshnessOf(latest),
            position = latest?.withAge(),
            battery = tracker?.batteryPct?.let { Battery(it, isLow = it <= own(global).lowBatteryPct.value) },
            isTrackerSuspect = isTrackerSuspect,
            intervals = intervals,
            searchLeft = intervals?.searchLeft(now),
            tracker =
                tracker?.let {
                    TrackerStatus(validFix?.withAge(), freshnessOf(validFix), it.isHeard(thresholds, global, now))
                },
        )
    }

    /** A tracker without a position only speaks from time to time, to say its battery. */
    private fun Node.isHeard(
        thresholds: FreshnessThresholds,
        global: AppSettings,
        now: Instant,
    ): Boolean {
        val patience = maxOf(thresholds.lost, global[Defaults.ALERT_UNKNOWN_PACE_SILENCE_SEC].seconds)
        return lastHeardAt?.let { now - it <= patience } == true
    }
}
