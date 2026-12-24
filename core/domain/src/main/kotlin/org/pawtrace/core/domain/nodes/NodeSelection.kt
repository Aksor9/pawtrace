package org.pawtrace.core.domain.nodes

import kotlin.time.Instant

/** What the user can ask of the nodes of a list (RF-NOD-02). */
public enum class NodeFilter {
    UNASSIGNED,
    ASSIGNED,

    /** It has sent a position. */
    WITH_GPS,

    /** Within `ui.nodesHeardWithinMin`. */
    HEARD_RECENTLY,
}

public enum class NodeOrder {
    LAST_HEARD,
    NAME,

    /** The strongest first. */
    SIGNAL,
}

/** Which nodes to show, and in which order. A node must pass every filter. */
public data class NodeSelection(
    public val filters: Set<NodeFilter> = emptySet(),
    public val order: NodeOrder = NodeOrder.LAST_HEARD,
) {
    /** Adds the filter or takes it away. No node is with and without an animal, so one replaces the other. */
    public fun toggled(filter: NodeFilter): NodeSelection {
        val opposite =
            when (filter) {
                NodeFilter.UNASSIGNED -> NodeFilter.ASSIGNED
                NodeFilter.ASSIGNED -> NodeFilter.UNASSIGNED
                NodeFilter.WITH_GPS, NodeFilter.HEARD_RECENTLY -> null
            }
        val others = filters.filterNot { it == filter || it == opposite }.toSet()
        return copy(filters = if (filter in filters) others else others + filter)
    }

    /**
     * Those that the user wants to see. A hidden one never is (RF-NOD-03).
     *
     * @param recent since when a node counts as heard recently.
     */
    public fun of(
        nodes: List<KnownNode>,
        recent: Instant,
    ): List<KnownNode> =
        nodes
            .filter { known -> !known.node.hidden && filters.all { known.passes(it, recent) } }
            .sortedWith(order.comparator.thenBy { it.node.num.value })

    private fun KnownNode.passes(
        filter: NodeFilter,
        recent: Instant,
    ): Boolean =
        when (filter) {
            NodeFilter.UNASSIGNED -> wearer == null
            NodeFilter.ASSIGNED -> wearer != null
            NodeFilter.WITH_GPS -> position != null
            NodeFilter.HEARD_RECENTLY -> node.lastHeardAt.let { it != null && it >= recent }
        }

    private val NodeOrder.comparator: Comparator<KnownNode>
        get() =
            when (this) {
                NodeOrder.LAST_HEARD -> compareBy(nullsLast(reverseOrder())) { it.node.lastHeardAt }
                NodeOrder.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.node.displayName }
                NodeOrder.SIGNAL -> compareBy(nullsLast(reverseOrder())) { it.node.lastSnr }
            }
}
