package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.freshness.EffectiveIntervalResolver
import org.pawtrace.core.domain.freshness.Pace
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.repository.IntervalRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.Subject
import kotlin.time.Duration

/** What is stored about an animal, together. */
public data class AnimalRecord(
    public val subject: Subject,
    public val species: Species? = null,
    public val groups: Set<GroupId> = emptySet(),
    /** The one that it wears now. */
    public val tracker: Node? = null,
    /** Its positions wait until the user says that its tracker, whose key has changed, is the same one. */
    public val isTrackerSuspect: Boolean = false,
    /** The most recent position. */
    public val latest: PositionFix? = null,
    /** The last ones of its tracker, newest first. */
    public val recent: List<PositionFix> = emptyList(),
    /** Of its tracker, if the app has ever changed them. */
    public val intervals: IntervalState? = null,
) {
    /** The last one that its tracker has said itself. What the gateway remembers says less. */
    private val heard: PositionFix? get() = recent.firstOrNull { it.source != PositionSource.NODEDB }

    /** The one that its positions use, or `null` until there is one. */
    internal val channelIndex: Int? get() = heard?.channel?.index

    /** What the template of the collars asks for and its positions do not bring (RF-PRV-05). */
    internal fun missingDetails(settings: AppSettings): Set<PositionFlag> {
        val fix = heard ?: return emptySet()
        val missing =
            setOfNotNull(
                PositionFlag.ALTITUDE.takeIf { fix.altitudeM == null },
                PositionFlag.DOP.takeIf { fix.pdop == null },
                PositionFlag.SATINVIEW.takeIf { fix.satellitesInView == null },
            )
        return missing intersect
            NodeTemplate.TRACKER
                .valuesIn(settings)
                .positionFlags
                .orEmpty()
    }

    /** Its positions go in one whose key everyone knows. Without a [gateway] nobody can say it. */
    internal fun isChannelPublic(gateway: GatewayInfo?): Boolean =
        gateway != null && (channelIndex ?: 0) in gateway.publicChannels

    /** The settings that it has with these [global] ones. */
    public fun own(global: AppSettings): EffectiveSubjectSettings =
        EffectiveSubjectSettings(subject.overrides, species, global)

    /**
     * What it did before its interval changed says nothing. Its own interval only counts until its pace is
     * seen, because anyone can change it with another app.
     */
    public fun pace(global: AppSettings): Pace {
        val change = intervals?.takeIf { it.status == IntervalStatus.CONFIRMED }
        val since = change?.confirmedAt ?: return paceSince(recent, confirmed = null, global)
        val after = recent.filter { it.rxTime >= since }
        val isSeen =
            change.profile == IntervalProfile.NORMAL && EffectiveIntervalResolver.observed(after, global) != null
        return paceSince(after, change.confirmedPace.takeUnless { isSeen }, global)
    }

    private fun paceSince(
        fixes: List<PositionFix>,
        confirmed: Duration?,
        global: AppSettings,
    ) = EffectiveIntervalResolver.paceOf(confirmed, fixes, own(global), global)
}

/** Joins the repositories that know something about the animals. */
public class AnimalRecords(
    private val subjects: SubjectRepository,
    private val nodes: NodeRepository,
    private val positions: PositionRepository,
    private val intervals: IntervalRepository,
    private val settings: SettingsRepository,
) {
    /** Those that are not archived, sorted by name. */
    public val all: Flow<List<AnimalRecord>> =
        flow {
            val history = RecentFixes(positions)
            emitAll(
                combine(animals(), positions.latest, intervals.states, settings.settings) {
                    animals,
                    latest,
                    changed,
                    global,
                    ->
                    animals.map { animal ->
                        val fix = latest[animal.subject.id]
                        val collar = animal.tracker?.num
                        animal.copy(
                            latest = fix,
                            recent = history.of(collar, fix, global.neededFixes()),
                            intervals = changed.find { it.node == collar },
                        )
                    }
                },
            )
        }

    /** The positions of its tracker in the last [duration] before the most recent one, newest first. */
    internal suspend fun historyOf(
        animal: AnimalRecord,
        duration: Duration,
    ): List<PositionFix> {
        val tracker = animal.tracker
        val latest = animal.recent.firstOrNull()
        if (tracker == null || latest == null) return emptyList()
        return positions.recentSince(tracker.num, latest.fixTime - duration).getOrNull().orEmpty()
    }

    private fun animals(): Flow<List<AnimalRecord>> {
        val kinds = combine(subjects.species, subjects.groups, ::Pair)
        return combine(
            subjects.subjects,
            kinds,
            nodes.nodes,
            nodes.assignments,
        ) { all, (species, groups), nodes, worn ->
            val speciesById = species.associateBy { it.id }
            val nodesByNum = nodes.associateBy { it.num }
            val active = worn.filter { it.isActive }.associateBy { it.subjectId }
            all.filterNot { it.archived }.map { subject ->
                AnimalRecord(
                    subject = subject,
                    species = speciesById[subject.speciesId],
                    groups = groups.filter { subject.id in it.members }.map { it.id }.toSet(),
                    tracker = nodesByNum[active[subject.id]?.nodeNum],
                    isTrackerSuspect = active[subject.id]?.isSuspect == true,
                )
            }
        }.distinctUntilChanged()
    }

    /**
     * For the pace, to confirm the alerts and for the search. Some can come from the node database, which do not
     * count, and the trend of the signal compares the last ones with those before.
     */
    private fun AppSettings.neededFixes(): Int {
        val count =
            maxOf(
                get(Defaults.FRESH_OBSERVED_INTERVAL_FIXES),
                get(Defaults.ALERT_CONFIRM_FIXES),
                maxOf(get(Defaults.SEARCH_MOVEMENT_MIN_FIXES), get(Defaults.SEARCH_SIGNAL_PACKETS)),
            )
        return count + count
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
        val recent = known ?: (key to positions.recent(node, count).getOrNull().orEmpty())
        cache[node] = recent
        return recent.second
    }
}
