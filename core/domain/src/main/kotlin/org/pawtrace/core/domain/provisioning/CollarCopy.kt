package org.pawtrace.core.domain.provisioning

import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.time.Instant

/**
 * How a collar was after the last change that the app made to it, to leave it as it was if somebody resets it
 * (RF-PRV-06).
 */
public data class CollarCopy(
    public val node: NodeNum,
    /**
     * Without what belongs to the group, which is that of the node of the user when the collar is written again,
     * and without secrets.
     */
    public val configuration: NodeConfiguration,
    public val isBluetoothOn: Boolean = true,
    /** When the collar was last known to be like this. */
    public val savedAt: Instant,
) {
    init {
        require(configuration == configuration.ownPart) { "The network and the PIN are kept in another place" }
    }

    /** `null` if the collar did not say it. */
    public val name: String? get() = configuration.name?.long

    /** The collar has said by radio which nodes it obeys now. */
    public fun obeying(
        keys: Set<PublicKey>,
        at: Instant,
    ): CollarCopy = changedTo(copy(configuration = configuration.copy(administrators = keys)), at)

    public fun withBluetooth(
        isOn: Boolean,
        at: Instant,
    ): CollarCopy = changedTo(copy(isBluetoothOn = isOn), at)

    /** Whether the [collar] has lost what this says: it has no region, or it obeys nobody that it obeyed. */
    public fun isLostIn(collar: NodeSnapshot): Boolean {
        val obeyed = configuration.administrators.orEmpty()
        val obeysNobody = obeyed.isNotEmpty() && obeyed.none { it in collar.configuration.administrators.orEmpty() }
        return collar.node.nodeNum == node && (collar.isNew || obeysNobody)
    }

    /** What the collar repeats does not make it newer. */
    private fun changedTo(
        other: CollarCopy,
        at: Instant,
    ) = if (other == this) this else other.copy(savedAt = at)

    public companion object {
        public fun of(
            node: NodeNum,
            configuration: NodeConfiguration,
            at: Instant,
        ): CollarCopy = CollarCopy(node, configuration.ownPart, configuration.bluetooth?.isOn != false, at)
    }
}

/** Nobody has set it up since it left the factory, or since it was reset. */
public val NodeSnapshot.isNew: Boolean get() = configuration.region == null

private val NodeConfiguration.ownPart: NodeConfiguration
    get() =
        copy(
            region = null,
            radioPreset = null,
            frequencySlot = null,
            mainChannel = null,
            positionInOtherChannels = null,
            bluetooth = null,
        )
