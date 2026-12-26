package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.SubjectId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours

private val nala = SubjectId("nala")
private val bimba = SubjectId("bimba")
private val collar = NodeNum(1)
private val spare = NodeNum(2)
private val later = Samples.START + 1.hours
private val oldKey = PublicKey("b2xk")
private val newKey = PublicKey("bmV3")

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
        case("of what is said about a collar, the last one stays") { repository ->
            val first = Samples.owned(collar, Samples.START)
            repository.saveCollar(first).assertNotFound()
            repository.givenNodes()
            repository.saveCollar(first).assertOk()
            repository.update(Node(collar, longName = "Collar")).assertOk()
            repository.saveCollar(Samples.owned(spare, Samples.START)).assertOk()
            val second = first.copy(intervals = TrackerIntervals(positionSec = 300, gpsSec = 60), setUpAt = later)
            repository.saveCollar(second).assertOk()
            repository.saveCollar(first).assertOk()
            assertEquals(listOf(second, Samples.owned(spare, Samples.START)), repository.collars.first())
        }
        case("a collar obeys whoever it said the last time") { repository ->
            repository.saveAdministrators(collar, setOf(oldKey)).assertNotFound()
            repository.givenNodes()
            repository.saveAdministrators(collar, setOf(oldKey, newKey)).assertOk()
            repository.saveAdministrators(spare, emptySet()).assertOk()
            assertEquals(
                mapOf(collar to setOf(oldKey, newKey), spare to emptySet()),
                repository.administrators.first(),
            )
            repository.saveAdministrators(collar, setOf(newKey)).assertOk()
            assertEquals(setOf(newKey), repository.administrators.first()[collar])
        }
        case("the Bluetooth of a collar is as it said the last time") { repository ->
            repository.saveBluetooth(collar, BluetoothState.OFF).assertNotFound()
            repository.givenNodes()
            repository.saveBluetooth(collar, BluetoothState.FACTORY_PIN).assertOk()
            repository.saveBluetooth(spare, BluetoothState.OFF).assertOk()
            repository.saveBluetooth(collar, BluetoothState.OWN_PIN).assertOk()
            assertEquals(
                mapOf(collar to BluetoothState.OWN_PIN, spare to BluetoothState.OFF),
                repository.bluetooth.first(),
            )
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
        case("the first key that a node says is the good one") { repository ->
            repository.givenNodes()
            repository.assign(nala, collar, Samples.START).assertOk()
            repository.update(Node(collar, publicKey = oldKey)).assertOk()
            repository.update(Node(collar, publicKey = oldKey)).assertOk()
            val expected = NodeAssignment(nala, collar, Samples.START, publicKey = oldKey)
            assertEquals(listOf(expected), repository.assignments.first())
            assertEquals(nala, repository.subjectOf(collar))
        }
        case("a node with another key has no subject until the user trusts it") { repository ->
            repository.givenNodes()
            repository.update(Node(collar, publicKey = oldKey)).assertOk()
            repository.assign(nala, collar, Samples.START).assertOk()
            repository.update(Node(collar, publicKey = newKey)).assertOk()
            // The good one can still be there, so hearing it again solves nothing.
            repository.update(Node(collar, publicKey = oldKey)).assertOk()
            val old = NodeAssignment(nala, collar, Samples.START, publicKey = oldKey, newKey = newKey)
            assertEquals(listOf(old), repository.assignments.first())
            assertNull(repository.subjectOf(collar))

            repository.trustNewKey(collar, later).assertOk()
            assertEquals(nala, repository.subjectOf(collar))
            val expected =
                listOf(old.copy(unassignedAt = later), NodeAssignment(nala, collar, later, publicKey = newKey))
            assertEquals(expected, repository.assignments.first())
            // The gateway never forgets the first key, and repeats it every time that the phone connects.
            repository.update(Node(collar, publicKey = oldKey)).assertOk()
            assertEquals(expected, repository.assignments.first())
        }
        case("a node with another key can be put on another subject") { repository ->
            repository.givenNodes()
            repository.update(Node(collar, publicKey = oldKey)).assertOk()
            repository.assign(nala, collar, Samples.START).assertOk()
            repository.update(Node(collar, publicKey = newKey)).assertOk()
            repository.assign(bimba, collar, later).assertOk()
            assertEquals(bimba, repository.subjectOf(collar))
        }
        case("there is nothing to trust in a node without subject or with the same key") { repository ->
            repository.givenNodes()
            repository.trustNewKey(collar, later).assertNotFound()
            repository.assign(nala, collar, Samples.START).assertOk()
            repository.trustNewKey(collar, later).assertOk()
            assertEquals(listOf(NodeAssignment(nala, collar, Samples.START)), repository.assignments.first())
        }
    }

private suspend fun NodeRepository.givenNodes() {
    update(Node(collar)).assertOk()
    update(Node(spare)).assertOk()
}
