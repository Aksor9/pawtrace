package org.pawtrace.core.domain.mesh

import org.pawtrace.core.common.AppError
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PublicKey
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

    /** [node] said how often it works now, because someone asked or because a change is done. */
    public data class IntervalsReported(
        public val node: NodeNum,
        public val intervals: TrackerIntervals,
        /** When it moves it can also speak earlier, so its interval does not say how often it is heard. */
        public val hasSmartBroadcast: Boolean = false,
    ) : MeshEvent

    /** [node] said which gateways it obeys, because someone asked or because a change is done. */
    public data class AdministratorsReported(
        public val node: NodeNum,
        public val keys: Set<PublicKey>,
    ) : MeshEvent

    /** [node] said who can connect to it by Bluetooth, because someone asked or because a change is done. */
    public data class BluetoothReported(
        public val node: NodeNum,
        public val access: BluetoothAccess,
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
