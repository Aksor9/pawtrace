package org.pawtrace.core.domain.mesh

import org.pawtrace.core.common.AppError
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Telemetry

/** Something that arrived from the mesh, already translated to types of the domain. */
public sealed interface MeshEvent {
    /** The position is not attributed to any subject or outing yet: ingestion does it. */
    public data class PositionReceived(
        public val fix: PositionFix,
    ) : MeshEvent

    /** [node] has only the fields that the packet carried. */
    public data class NodeUpdated(
        public val node: Node,
    ) : MeshEvent

    public data class TelemetryReceived(
        public val telemetry: Telemetry,
    ) : MeshEvent

    /** A command moved to another state. */
    public data class CommandResult(
        public val command: CommandHandle,
        public val status: CommandStatus,
        /** Why it failed, if someone said it. */
        public val error: AppError? = null,
    ) : MeshEvent

    /** The gateway said how many more packets fit in its queue to the radio. */
    public data class QueueReported(
        public val free: Int,
    ) : MeshEvent

    /** A packet that the app does not use. It is only counted, for the diagnostics. */
    public data class PacketIgnored(
        public val reason: IgnoredReason,
    ) : MeshEvent
}

public enum class IgnoredReason {
    /** The gateway cannot decrypt it: it belongs to other people. */
    ENCRYPTED,
    UNUSED_PORT,
    MALFORMED,
}
