package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.diagnostics.PacketFilter
import org.pawtrace.core.domain.diagnostics.PacketLog
import org.pawtrace.core.domain.diagnostics.PacketRecord

public class InMemoryPacketLog : PacketLog {
    private val packets = MutableStateFlow(emptyList<PacketRecord>())

    override fun latest(
        filter: PacketFilter,
        limit: Int,
    ): Flow<List<PacketRecord>> = packets.map { all -> all.asReversed().filter { it matches filter }.take(limit) }

    override suspend fun add(
        packet: PacketRecord,
        keep: Int,
    ): AppResult<Unit> {
        packets.update { (it + packet).takeLast(keep) }
        return DONE
    }

    private infix fun PacketRecord.matches(filter: PacketFilter): Boolean {
        val isOfNode = filter.node == null || filter.node == source || filter.node == destination
        return isOfNode && (filter.direction ?: direction) == direction && (filter.kind ?: kind) == kind
    }
}
