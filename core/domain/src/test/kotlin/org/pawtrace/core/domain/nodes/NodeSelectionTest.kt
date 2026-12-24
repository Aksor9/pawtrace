package org.pawtrace.core.domain.nodes

import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/** RF-NOD-02 and RF-NOD-03. */
class NodeSelectionTest {
    private val now = Samples.START
    private val collar =
        KnownNode(
            Node(NodeNum(1), longName = "nala's collar", lastHeardAt = now - 5.minutes, lastSnr = 4f),
            wearer = Samples.subject("Nala"),
            position = Samples.fix(minute = 0, node = NodeNum(1)),
        )
    private val spare =
        KnownNode(
            Node(NodeNum(2), shortName = "BOX", lastHeardAt = now - 90.minutes),
            position = Samples.fix(minute = 0, node = NodeNum(2)),
        )
    private val stranger = KnownNode(Node(NodeNum(3), longName = "Ana", lastHeardAt = now, lastSnr = -12f))
    private val silent = KnownNode(Node(NodeNum(4)))
    private val hidden = KnownNode(Node(NodeNum(5), lastHeardAt = now, hidden = true))
    private val all = listOf(hidden, silent, stranger, spare, collar)

    private fun NodeSelection.nodes() = of(all, recent = now - 60.minutes)

    @Test
    fun `without filters it shows all but the hidden ones, the last heard first`() {
        assertEquals(listOf(stranger, collar, spare, silent), NodeSelection().nodes())
    }

    @Test
    fun `each filter leaves its own`() {
        val expected =
            mapOf(
                NodeFilter.UNASSIGNED to listOf(stranger, spare, silent),
                NodeFilter.ASSIGNED to listOf(collar),
                NodeFilter.WITH_GPS to listOf(collar, spare),
                NodeFilter.HEARD_RECENTLY to listOf(stranger, collar),
            )
        assertEquals(expected, NodeFilter.entries.associateWith { NodeSelection(setOf(it)).nodes() })
    }

    @Test
    fun `a node must pass every filter`() {
        val selection = NodeSelection().toggled(NodeFilter.WITH_GPS).toggled(NodeFilter.UNASSIGNED)
        assertEquals(listOf(spare), selection.nodes())
        assertEquals(emptyList(), selection.toggled(NodeFilter.HEARD_RECENTLY).nodes())
    }

    @Test
    fun `asking for those with an animal forgets those without it, and asking twice for the same undoes it`() {
        val unassigned = NodeSelection().toggled(NodeFilter.WITH_GPS).toggled(NodeFilter.UNASSIGNED)
        val assigned = unassigned.toggled(NodeFilter.ASSIGNED)
        assertEquals(setOf(NodeFilter.WITH_GPS, NodeFilter.ASSIGNED), assigned.filters)
        assertEquals(unassigned, assigned.toggled(NodeFilter.UNASSIGNED))
        assertEquals(setOf(NodeFilter.WITH_GPS), assigned.toggled(NodeFilter.ASSIGNED).filters)
    }

    @Test
    fun `the user chooses the order, and what a node does not say goes last`() {
        // One without a name has its number, which starts with a sign.
        assertEquals(listOf(silent, stranger, spare, collar), NodeSelection(order = NodeOrder.NAME).nodes())
        assertEquals(listOf(collar, stranger, spare, silent), NodeSelection(order = NodeOrder.SIGNAL).nodes())
    }
}
