package org.pawtrace.core.domain.mesh

import org.pawtrace.core.model.NodeNum

/** Identifies a command sent to the mesh. */
@JvmInline
public value class CommandId(
    public val value: Long,
)

/** Reference to follow a command through the [MeshEvent.CommandResult] events. */
public data class CommandHandle(
    public val id: CommandId,
    public val node: NodeNum,
)

/** State of a remote command (SDD §11.6). */
public enum class CommandStatus(
    public val isFinal: Boolean,
) {
    QUEUED(isFinal = false),
    SENT(isFinal = false),
    ACKNOWLEDGED(isFinal = false),
    ANSWERED(isFinal = true),
    FAILED(isFinal = true),
    EXPIRED(isFinal = true),
}
