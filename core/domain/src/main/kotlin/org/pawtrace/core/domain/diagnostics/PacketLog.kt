package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Reception
import kotlin.time.Instant

/** The packets that went through the gateway (RF-DIA-01). It is only for the diagnostics, so it can lose some. */
public interface PacketLog {
    /** The last ones that match [filter], newest first. */
    public fun latest(
        filter: PacketFilter,
        limit: Int,
    ): Flow<List<PacketRecord>>

    /** Forgets the oldest ones when there are more than [keep]. */
    public suspend fun add(
        packet: PacketRecord,
        keep: Int,
    ): AppResult<Unit>
}

/** A packet without what it says, which can be a place, a message or a key. */
public data class PacketRecord(
    public val at: Instant,
    public val direction: PacketDirection,
    public val kind: PacketKind,
    /** The number of the kind in the protocol, or `null` if nobody here can decrypt it. */
    public val port: Int?,
    /** `null` for the gateway, which does not write its number in what it sends. */
    public val source: NodeNum?,
    /** `null` for all of them. */
    public val destination: NodeNum?,
    /** Of what it says, without the header. */
    public val sizeBytes: Int,
    /** How the gateway heard it. There is nothing in those that it sends. */
    public val reception: Reception = Reception(),
)

public enum class PacketDirection { RECEIVED, SENT }

public enum class PacketKind {
    POSITION,
    NODE_INFO,
    TELEMETRY,
    TEXT,

    /** Whether another one arrived. */
    ROUTING,

    /** The configuration of a node. */
    ADMIN,

    /** Of other people. */
    ENCRYPTED,
    OTHER,
}

/** `null` for any. */
public data class PacketFilter(
    public val direction: PacketDirection? = null,
    public val kind: PacketKind? = null,
    /** It sends the packet or receives it. */
    public val node: NodeNum? = null,
)
