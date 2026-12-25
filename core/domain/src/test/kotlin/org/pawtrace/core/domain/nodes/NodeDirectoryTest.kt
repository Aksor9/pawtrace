package org.pawtrace.core.domain.nodes

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

class NodeDirectoryTest {
    private val nodes = InMemoryNodeRepository()
    private val subjects = InMemorySubjectRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val mesh = FakeMeshGateway()
    private val directory = NodeDirectory(nodes, subjects, positions, mesh)
    private val done = AppResult.Ok(Unit)

    @Test
    fun `it joins each node with who wears it now and where it was`() =
        runTest {
            val nala = Samples.subject("Nala")
            val bimba = Samples.subject("Bimba")
            val gateway = NodeNum(9)
            assertEquals(done, subjects.saveSpecies(Samples.DOG))
            listOf(nala, bimba).forEach { assertEquals(done, subjects.save(it)) }
            assertEquals(done, nodes.update(Node(gateway)))
            val fix = Samples.fix(minute = 1, subject = nala.id)
            assertEquals(AppResult.Ok(true), positions.ingest(fix))
            assertEquals(done, nodes.assign(nala.id, Samples.NODE, Samples.START))
            assertEquals(done, nodes.assign(bimba.id, Samples.NODE, Samples.START + 5.minutes))
            mesh.connectionState.value =
                ConnectionState.Ready(GatewayTarget.Simulated("walk"), GatewayInfo(gateway, "2.7.0"))

            val expected =
                listOf(KnownNode(Node(gateway), isGateway = true), KnownNode(fix.toNode(), bimba, fix))
            assertEquals(expected, directory.nodes.first())
            assertEquals(done, subjects.save(Samples.subject("Kira").copy(archived = true)))
            assertEquals(listOf(Candidate(bimba, expected.last()), Candidate(nala)), directory.candidates.first())
        }

    @Test
    fun `it knows which nodes anyone could open`() =
        runTest {
            val gateway = NodeNum(9)
            listOf(gateway, Samples.NODE, NodeNum(3)).forEach { assertEquals(done, nodes.update(Node(it))) }
            nodes.saveBluetooth(Samples.NODE, BluetoothState.FACTORY_PIN)
            nodes.saveBluetooth(gateway, BluetoothState.NO_PIN)

            suspend fun open() =
                directory.nodes
                    .first()
                    .filter { it.isOpen }
                    .map { it.node.num }
            assertEquals(setOf(gateway, Samples.NODE), open().toSet())
            // What the connected node says is newer than what was written down.
            val info = GatewayInfo(gateway, "2.7.0", bluetooth = BluetoothState.OWN_PIN)
            mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Simulated("walk"), info)
            assertEquals(listOf(Samples.NODE), open())
        }
}
