package org.pawtrace.core.domain.provisioning

import org.pawtrace.core.domain.command.CommandReport
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.time.Instant

/** One of the gateways that a collar obeys. */
public data class Administrator(
    public val key: PublicKey,
    /** The node that has the key. `null` if the phone does not know any. */
    public val node: NodeNum? = null,
    public val name: String? = null,
    /** The gateway of this phone. */
    public val isMine: Boolean = false,
    /** That of whoever set up the collar. */
    public val isOwner: Boolean = false,
)

/** Who can change a collar (RF-EXP-05). */
public data class CollarAccess(
    /** What it is called. */
    public val collar: String,
    /** How many can be. */
    public val limit: Int,
    /** `null` until the collar says who they are. */
    public val administrators: List<Administrator>? = null,
    /** When it said it. */
    public val saidAt: Instant? = null,
    /** `null` if nobody set it up with the app, or if nobody has said who. */
    public val owner: NodeContact? = null,
    /** The gateway of this phone, while it is connected. */
    public val own: NodeContact? = null,
    /** Nodes that could be another one. The last one heard goes first. */
    public val candidates: List<Node> = emptyList(),
    /** The last thing that the user has asked, whether it is over or not. */
    public val request: CommandReport? = null,
    /** How its Bluetooth is. `null` until the phone knows it. */
    public val bluetooth: BluetoothState? = null,
    /** When the collar said it. `null` if the phone knows it because it set up the collar. */
    public val bluetoothSaidAt: Instant? = null,
) {
    public val isBusy: Boolean get() = request?.record?.isFinished == false

    public val isFull: Boolean get() = administrators.orEmpty().size >= limit

    /** Whether the word of this phone is good. Without an owner, that of any administrator is. */
    public val canChange: Boolean
        get() {
            val isAdministrator = administrators.orEmpty().any { it.isMine }
            return isAdministrator && (owner == null || owner.publicKey == own?.publicKey)
        }

    /**
     * Whether this phone can take [administrator] away. Its own gateway stays, because without it nobody here
     * could undo it.
     */
    public fun canRemove(administrator: Administrator): Boolean = canChange && !administrator.isMine
}
