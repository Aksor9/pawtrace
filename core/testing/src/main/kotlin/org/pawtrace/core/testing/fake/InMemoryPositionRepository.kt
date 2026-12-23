package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

public class InMemoryPositionRepository(
    private val nodes: NodeRepository = InMemoryNodeRepository(),
) : PositionRepository {
    private val fixes = MutableStateFlow(emptyList<PositionFix>())

    override val latest: Flow<Map<SubjectId, PositionFix>> =
        fixes.map { all ->
            all
                .mapNotNull { fix -> fix.subjectId?.let { it to fix } }
                .groupBy({ (id, _) -> id }, { (_, fix) -> fix })
                .mapValues { (_, own) -> own.maxBy { it.fixTime } }
        }

    override fun track(
        subjectId: SubjectId,
        since: Instant,
    ): Flow<List<PositionFix>> =
        fixes.map { all ->
            all.filter { it.subjectId == subjectId && it.fixTime >= since }.sortedBy { it.fixTime }
        }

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

    override suspend fun ingest(fix: PositionFix): AppResult<Boolean> {
        if (fixes.value.any { it.nodeNum == fix.nodeNum && it.isRepeatedBy(fix) }) return AppResult.Ok(false)
        fixes.update { it + fix }
        nodes.update(fix.toNode())
        return AppResult.Ok(true)
    }

    private fun PositionFix.isRepeatedBy(news: PositionFix): Boolean =
        if (news.packetId != null) {
            packetId == news.packetId
        } else {
            fixTime == news.fixTime && position == news.position
        }
}
