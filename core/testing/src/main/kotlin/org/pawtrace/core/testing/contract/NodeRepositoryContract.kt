package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours

private val nala = SubjectId("nala")
private val bimba = SubjectId("bimba")
private val collar = NodeNum(1)
private val spare = NodeNum(2)
private val later = Samples.START + 1.hours

/** An implementation whose storage needs the subjects to exist must create `nala` and `bimba` first. */
public val NodeRepositoryContract: PortContract<NodeRepository> =
    PortContract {
        case("a packet completes what is known and erases nothing") { repository ->
            repository.update(Node(spare)).assertOk()
            repository.update(Node(collar, longName = "Collar", lastHeardAt = later, batteryPct = 90)).assertOk()
            repository.update(Node(collar, hwModel = "RAK4631", lastHeardAt = Samples.START)).assertOk()
            val expected =
                Node(collar, longName = "Collar", hwModel = "RAK4631", lastHeardAt = later, batteryPct = 90)
            assertEquals(listOf(expected, Node(spare)), repository.nodes.first())
        }
        case("only the user hides and shows a node") { repository ->
            repository.setHidden(collar, hidden = true).assertNotFound()
            repository.update(Node(collar)).assertOk()
            repository.setHidden(collar, hidden = true).assertOk()
            repository.update(Node(collar, longName = "Collar")).assertOk()
            assertEquals(listOf(true), repository.nodes.first().map { it.hidden })
            repository.setHidden(collar, hidden = false).assertOk()
            assertEquals(listOf(false), repository.nodes.first().map { it.hidden })
        }
        case("a node moved to another subject leaves the first one") { repository ->
            repository.givenNodes()
            repository.assign(nala, collar, Samples.START).assertOk()
            assertEquals(nala, repository.subjectOf(collar))
            repository.assign(bimba, collar, later).assertOk()
            assertEquals(bimba, repository.subjectOf(collar))
            val expected =
                listOf(
                    NodeAssignment(nala, collar, Samples.START, unassignedAt = later),
                    NodeAssignment(bimba, collar, later),
                )
            assertEquals(expected, repository.assignments.first())
        }
        case("a subject with a new node leaves the previous one") { repository ->
            repository.givenNodes()
            repository.assign(nala, collar, Samples.START).assertOk()
            repository.assign(nala, spare, later).assertOk()
            assertNull(repository.subjectOf(collar))
            assertEquals(nala, repository.subjectOf(spare))
            assertEquals(1, repository.assignments.first().count { it.isActive })
        }
        case("a node that was never heard can not be assigned") { repository ->
            repository.assign(nala, collar, Samples.START).assertNotFound()
            assertEquals(emptyList(), repository.assignments.first())
        }
        case("repeating an assignment changes nothing") { repository ->
            repository.givenNodes()
            repository.assign(nala, collar, Samples.START).assertOk()
            repository.assign(nala, collar, later).assertOk()
            assertEquals(listOf(NodeAssignment(nala, collar, Samples.START)), repository.assignments.first())
        }
        case("ending an assignment keeps it in the history") { repository ->
            repository.givenNodes()
            repository.unassign(collar, later).assertNotFound()
            repository.assign(nala, collar, Samples.START).assertOk()
            repository.unassign(collar, later).assertOk()
            assertNull(repository.subjectOf(collar))
            assertEquals(listOf(NodeAssignment(nala, collar, Samples.START, later)), repository.assignments.first())
            repository.unassign(collar, later).assertNotFound()
        }
    }

private suspend fun NodeRepository.givenNodes() {
    update(Node(collar)).assertOk()
    update(Node(spare)).assertOk()
}
