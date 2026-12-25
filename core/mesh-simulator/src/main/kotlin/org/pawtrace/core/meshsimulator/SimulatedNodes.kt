package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.model.NodeNum
import java.util.concurrent.ConcurrentHashMap

/** What each node of a [scenario] keeps when the connection ends, as the real ones do. */
internal class SimulatedNodes(
    private val scenario: Scenario,
) {
    /** The node of the user. */
    val gateway = NodeNum(scenario.gateway.nodeNum)

    private val collars: Map<NodeNum, Pair<String, SimulatedNode>> =
        scenario.nodes.flatMap { spec -> spec.each().map { (num, name) -> num to (name to spec) } }.toMap()
    private val beginning = Beginning(scenario)
    private val configurations = ConcurrentHashMap<NodeNum, NodeConfiguration>()

    /** Those that the gateway has in its database. */
    private val known = ConcurrentHashMap.newKeySet<NodeNum>()

    fun hasNode(node: NodeNum): Boolean = node == gateway || node in collars

    fun configurationOf(node: NodeNum): NodeConfiguration =
        configurations.getOrPut(node) { beginning.of(collars[node]) }

    fun change(
        node: NodeNum,
        values: NodeConfiguration,
    ) {
        configurations[node] = configurationOf(node).updatedWith(values)
    }

    fun reset(node: NodeNum) {
        configurations[node] = beginning.fromTheFactory(node)
    }

    /** Whether the gateway and the [collar] talk in the same way and with the same key. */
    fun isInTheMesh(collar: NodeNum): Boolean {
        val own = configurationOf(gateway)
        val other = configurationOf(collar)
        return own.region != null &&
            own.region == other.region &&
            own.radioPreset == other.radioPreset &&
            own.frequencySlot == other.frequencySlot &&
            own.mainChannel?.let { it.name to it.key } == other.mainChannel?.let { it.name to it.key }
    }

    /** Whether the [collar] accepts the orders of the gateway. */
    fun obeys(collar: NodeNum): Boolean = beginning.keyOf(gateway) in configurationOf(collar).administrators.orEmpty()

    /** Those that need the user: the gateway can not hear them, and the phone can. */
    fun unheard(): List<Pair<NodeNum, String>> =
        collars.filterKeys { !isInTheMesh(it) }.map { (num, collar) ->
            num to (configurationOf(num).name?.long ?: collar.first)
        }

    fun isKnown(collar: NodeNum): Boolean = collar in known || collars[collar]?.second?.isNew == false

    fun remember(collar: NodeNum) {
        known += collar
    }

    /** As in a real node, there is no key until somebody sets the region. */
    fun contactOf(node: NodeNum): NodeContact? {
        val configuration = configurationOf(node)
        val name = configuration.name
        return if (configuration.region == null ||
            name == null
        ) {
            null
        } else {
            NodeContact(node, name, beginning.keyOf(node))
        }
    }

    fun modelOf(node: NodeNum): String? =
        if (node == gateway) scenario.gateway.hwModel else collars[node]?.second?.hwModel
}
