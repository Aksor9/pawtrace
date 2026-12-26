package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PublicKey
import java.util.Base64
import kotlin.random.Random

/** How the nodes of a [scenario] are before anybody changes them. */
internal class Beginning(
    private val scenario: Scenario,
) {
    /** @param collar its name and what it is, or `null` for the node of the user. */
    fun of(collar: Pair<String, SimulatedNode>?): NodeConfiguration {
        val (name, spec) = collar ?: return ofTheGateway()
        val named = NodeName(name, name.takeLast(SHORT_NAME_LENGTH))
        return if (spec.isNew) FactoryConfiguration.copy(name = named) else spec.asTheGateway().copy(name = named)
    }

    /** With the name that the firmware gives to all the new nodes. */
    fun fromTheFactory(node: NodeNum): NodeConfiguration {
        val end = node.userId.takeLast(SHORT_NAME_LENGTH)
        return FactoryConfiguration.copy(name = NodeName("Meshtastic $end", end))
    }

    fun keyOf(node: NodeNum): PublicKey = firstKeyOf(Random(scenario.seed xor node.value))

    private fun ofTheGateway(): NodeConfiguration =
        with(scenario.gateway) {
            val isPublic = 0 in publicChannels
            FactoryConfiguration.copy(
                region = region,
                mainChannel = if (isPublic) FactoryConfiguration.mainChannel else PrivateChannel,
                // As the app sets it up, so that the nodes of other people repeat what they say.
                frequencySlot = if (isPublic) FactoryConfiguration.frequencySlot else FrequencySlot.PUBLIC_MESH,
                name = NodeName(longName, longName.takeLast(SHORT_NAME_LENGTH)),
                bluetooth = if (isPublic) FactoryConfiguration.bluetooth else OwnPin,
            )
        }

    /** Somebody has already set it up. */
    private fun SimulatedNode.asTheGateway(): NodeConfiguration {
        val gateway = ofTheGateway()
        return gateway.copy(
            mainChannel = gateway.mainChannel?.copy(positionPrecisionBits = precisionBits),
            administrators = setOf(keyOf(NodeNum(scenario.gateway.nodeNum))),
            role = NodeRole.entries.find { it.name == role },
            positionBroadcastSec = positionIntervalSec,
            gpsUpdateSec = gpsIntervalSec,
            smartBroadcast = events.any { it is NodeEvent.SmartBroadcast },
            positionFlags = positionFlags,
            deviceTelemetrySec = telemetryIntervalSec,
        )
    }

    private companion object {
        const val SHORT_NAME_LENGTH = 4
    }
}

/** The first thing that a node does with its [random] numbers. */
internal fun firstKeyOf(random: Random) = PublicKey(Base64.getEncoder().encodeToString(random.nextBytes(KEY_BYTES)))

private const val KEY_BYTES = 32
