package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.freshness.EffectiveIntervalResolver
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
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** Joins what is stored about each animal into its current [SubjectStatus]. */
public class SubjectStatusMonitor(
    private val subjects: SubjectRepository,
    private val nodes: NodeRepository,
    private val positions: PositionRepository,
    private val alerts: AlertRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /**
     * The animals that are not archived, sorted by name. It emits when something changes and at every
     * `fresh.tickSec`, because positions get old even if nothing arrives.
     */
    public val statuses: Flow<List<SubjectStatus>> =
        flow {
            val history = RecentFixes(positions)
            val ticks = FreshnessTicker(clock, settings.settings).ticks
            emitAll(
                combine(
                    animals(),
                    positions.latest,
                    lost(),
                    settings.settings,
                    ticks,
                ) { animals, latest, lost, global, _ ->
                    // The time of the tick could be earlier than that of a position that has just arrived.
                    val now = clock.now()
                    animals.map { animal ->
                        val fix = latest[animal.subject.id]
                        val recent =
                            history.of(
                                animal.tracker?.num,
                                fix,
                                global[Defaults.FRESH_OBSERVED_INTERVAL_FIXES],
                            )
                        animal.status(fix, recent, animal.subject.id in lost, global, now)
                    }
                }.conflate(),
            )
        }

    private fun animals(): Flow<List<Animal>> =
        combine(subjects.subjects, subjects.species, nodes.nodes, nodes.assignments) { all, species, nodes, worn ->
            val speciesById = species.associateBy { it.id }
            val nodesByNum = nodes.associateBy { it.num }
            val active = worn.filter { it.isActive }.associateBy { it.subjectId }
            all.filterNot { it.archived }.map {
                val worn = active[it.id]
                Animal(it, speciesById[it.speciesId], nodesByNum[worn?.nodeNum], worn?.isSuspect == true)
            }
        }.distinctUntilChanged()

    /** Those with a critical alert. A warning is not enough (REV-06). */
    private fun lost(): Flow<Set<SubjectId>> =
        alerts.active
            .map { active -> active.filter { it.severity == Severity.CRITICAL }.mapNotNull { it.subjectId }.toSet() }
            .distinctUntilChanged()
}

private data class Animal(
    val subject: Subject,
    val species: Species?,
    val tracker: Node?,
    val isTrackerSuspect: Boolean,
) {
    fun status(
        fix: PositionFix?,
        recent: List<PositionFix>,
        isLost: Boolean,
        global: AppSettings,
        now: Instant,
    ): SubjectStatus {
        val own = EffectiveSubjectSettings(subject.overrides, species, global)
        // The confirmed interval of the tracker arrives with its profiles (S9-T03).
        val interval = EffectiveIntervalResolver.resolve(confirmed = null, recent, own, global)
        return SubjectStatus(
            subject = subject,
            freshness = FreshnessCalculator.compute(fix, FreshnessThresholds.of(interval, own, global), now, isLost),
            position =
                fix?.let {
                    LastPosition(
                        it,
                        FreshnessCalculator.age(it, now),
                        PositionUncertainty.of(it, global),
                    )
                },
            battery = tracker?.batteryPct?.let { Battery(it, isLow = it <= own.lowBatteryPct.value) },
            isTrackerSuspect = isTrackerSuspect,
        )
    }
}

/** Reads the last positions of a tracker again only when there is a new one. */
private class RecentFixes(
    private val positions: PositionRepository,
) {
    private data class Key(
        val latest: PositionFix?,
        val count: Int,
    )

    private val cache = mutableMapOf<NodeNum, Pair<Key, List<PositionFix>>>()

    suspend fun of(
        node: NodeNum?,
        latest: PositionFix?,
        count: Int,
    ): List<PositionFix> {
        if (node == null) return emptyList()
        val key = Key(latest, count)
        val known = cache[node]?.takeIf { (cached, _) -> cached == key }
        // Some can come from the node database, which do not count.
        val recent = known ?: (key to positions.recent(node, limit = count + count).getOrNull().orEmpty())
        cache[node] = recent
        return recent.second
    }
}
