package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.geo.TrackSimplifier
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** Where each animal has been lately (RF-MAP-04). */
public class SubjectTracks(
    private val subjects: SubjectRepository,
    private val positions: PositionRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /**
     * The last `pos.trackDurationMin` minutes of the animals that are not archived, oldest first and without
     * the points that `pos.trackSimplifyToleranceM` makes unnecessary.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    public val tracks: Flow<Map<SubjectId, List<LatLonE7>>> =
        combine(ids(), style()) { ids, style -> ids to style }
            .flatMapLatest { (ids, style) ->
                if (ids.isEmpty() || style.duration == Duration.ZERO) {
                    flowOf(emptyMap())
                } else {
                    combine(ids.map { id -> track(id, style).map { id to it } }) { it.toMap() }.conflate()
                }
            }

    /** The same for one animal. */
    @OptIn(ExperimentalCoroutinesApi::class)
    public fun of(id: SubjectId): Flow<List<LatLonE7>> =
        style().flatMapLatest { if (it.duration == Duration.ZERO) flowOf(emptyList()) else track(id, it) }

    private fun ids(): Flow<List<SubjectId>> =
        subjects.subjects
            .map { all -> all.filterNot { it.archived }.map { it.id } }
            .distinctUntilChanged()

    private fun style(): Flow<TrackStyle> =
        settings.settings
            .map {
                TrackStyle(
                    it[Defaults.POS_TRACK_DURATION_MIN].minutes,
                    it[Defaults.POS_TRACK_SIMPLIFY_TOLERANCE_M],
                )
            }.distinctUntilChanged()

    private fun track(
        id: SubjectId,
        style: TrackStyle,
    ): Flow<List<LatLonE7>> =
        positions.track(id, since = clock.now() - style.duration).map { fixes ->
            // The query started a while ago, so its first positions are already too old.
            val since = clock.now() - style.duration
            TrackSimplifier.simplify(
                fixes.filter { it.fixTime >= since }.map { it.position },
                style.toleranceM.toDouble(),
            )
        }

    private data class TrackStyle(
        val duration: Duration,
        val toleranceM: Int,
    )
}
