package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

public class InMemoryPositionRepository(
    private val nodes: NodeRepository = InMemoryNodeRepository(),
) : PositionRepository {
    private val fixes = MutableStateFlow(emptyList<PositionFix>())

    init {
        (nodes as? InMemoryNodeRepository)?.apply {
            onForgotten = { before, forgotten ->
                fixes.update { all ->
                    all.filterNot { it.nodeNum in forgotten || (it.subjectId == null && it.rxTime < before) }
                }
            }
            onTrusted = { old ->
                fixes.update { all ->
                    all.map {
                        val isWaiting = it.isAnonymousOf(old.nodeNum) && it.rxTime >= old.assignedAt
                        if (isWaiting) it.copy(subjectId = old.subjectId) else it
                    }
                }
            }
        }
    }

    override val latest: Flow<Map<SubjectId, PositionFix>> =
        fixes.map { all ->
            all
                .mapNotNull { fix -> fix.subjectId?.let { it to fix } }
                .groupBy({ (id, _) -> id }, { (_, fix) -> fix })
                .mapValues { (_, own) -> own.maxBy { it.fixTime } }
        }

    override val latestByNode: Flow<Map<NodeNum, PositionFix>> =
        fixes.map { all -> all.groupBy { it.nodeNum }.mapValues { (_, own) -> own.maxBy { it.fixTime } } }

    override fun track(
        subjectId: SubjectId,
        since: Instant,
    ): Flow<List<PositionFix>> =
        fixes.map { all ->
            all.filter { it.subjectId == subjectId && it.fixTime >= since }.sortedBy { it.fixTime }
        }

    override fun ofOuting(id: OutingId): Flow<List<PositionFix>> =
        fixes.map { all -> all.filter { it.outingId == id }.sortedBy { it.fixTime } }

    override fun arrivals(id: OutingId): Flow<List<PositionFix>> =
        fixes.map { all -> all.filter { it.outingId == id } }.news()

    /** Those that no other outing has. */
    internal fun addTo(outing: Outing) =
        fixes.update { all ->
            all.map {
                val isNew = it.outingId == null && it.subjectId in outing.subjects && it.fixTime >= outing.startedAt
                if (isNew) it.copy(outingId = outing.id) else it
            }
        }

    /** In the order in which they arrived. */
    internal fun all(): List<PositionFix> = fixes.value

    /** Those that are not here, without telling their nodes. */
    internal fun add(news: List<PositionFix>) =
        fixes.update { all ->
            news.fold(all) { known, fix ->
                if (known.any { it.nodeNum == fix.nodeNum && it.isRepeatedBy(fix) }) known else known + fix
            }
        }

    override fun latestOf(num: NodeNum): Flow<PositionFix?> =
        fixes.map { all -> all.filter { it.nodeNum == num }.maxByOrNull { it.fixTime } }

    override suspend fun recent(
        num: NodeNum,
        limit: Int,
    ): AppResult<List<PositionFix>> =
        AppResult.Ok(
            fixes.value
                .filter { it.nodeNum == num }
                .sortedByDescending { it.fixTime }
                .take(limit),
        )

    override suspend fun recentSince(
        num: NodeNum,
        since: Instant,
    ): AppResult<List<PositionFix>> {
        val all = fixes.value.filter { it.nodeNum == num }.sortedByDescending { it.fixTime }
        val (later, earlier) = all.partition { it.fixTime >= since }
        return AppResult.Ok(later + earlier.take(1))
    }

    override suspend fun ingest(fix: PositionFix): AppResult<Boolean> {
        if (fixes.value.any { it.nodeNum == fix.nodeNum && it.makesUseless(fix) }) return AppResult.Ok(false)
        fixes.update { all -> all.filterNot { fix.subjectId == null && it.isAnonymousOf(fix.nodeNum) } + fix }
        nodes.update(fix.toNode())
        return AppResult.Ok(true)
    }

    private fun PositionFix.makesUseless(news: PositionFix): Boolean =
        isRepeatedBy(news) || (news.subjectId == null && isAnonymousOf(news.nodeNum) && fixTime > news.fixTime)
}

private fun PositionFix.isAnonymousOf(num: NodeNum) = subjectId == null && nodeNum == num

private fun PositionFix.isRepeatedBy(news: PositionFix): Boolean =
    if (news.packetId != null) {
        packetId == news.packetId
    } else {
        fixTime == news.fixTime && position == news.position
    }
