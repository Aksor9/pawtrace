package org.pawtrace.core.domain.mesh

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.testing.fake.FakeMeshGateway
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class NodeFinderTest {
    private val near = NearbyGateway(GatewayTarget.Ble("24:6F:28:AA:BB:CC"), "Meshtastic bbcc", rssi = -60)

    private fun meshThat(result: Flow<AppResult<List<NearbyGateway>>>): MeshGateway =
        object : MeshGateway by FakeMeshGateway() {
            override fun search(profile: ProtocolProfile) = result
        }

    @Test
    fun `it shows what it finds until it ends`() =
        runTest {
            val mesh =
                meshThat(
                    flow {
                        delay(1.seconds)
                        emit(AppResult.Ok(listOf(near)))
                        delay(1.seconds)
                    },
                )
            val finder = NodeFinder(backgroundScope, mesh, DefaultProtocolProfile.value)
            assertEquals(NodeSearch(), finder.search.value)

            finder.start()
            runCurrent()
            assertEquals(NodeSearch(isRunning = true, found = emptyList()), finder.search.value)
            advanceTimeBy(1.5.seconds)
            assertEquals(NodeSearch(isRunning = true, found = listOf(near)), finder.search.value)
            advanceTimeBy(1.seconds)
            assertEquals(NodeSearch(found = listOf(near)), finder.search.value)

            finder.start()
            runCurrent()
            assertEquals(NodeSearch(isRunning = true, found = emptyList()), finder.search.value)
        }

    @Test
    fun `what it has found stays when the user stops it`() =
        runTest {
            val mesh =
                meshThat(
                    flow {
                        emit(AppResult.Ok(listOf(near)))
                        awaitCancellation()
                    },
                )
            val finder = NodeFinder(backgroundScope, mesh, DefaultProtocolProfile.value)

            finder.start()
            runCurrent()
            finder.stop()
            runCurrent()

            assertEquals(NodeSearch(found = listOf(near)), finder.search.value)
        }

    @Test
    fun `it says why it cannot search`() =
        runTest {
            val mesh = meshThat(flow { emit(AppResult.Err(AppError.BluetoothOff)) })
            val finder = NodeFinder(backgroundScope, mesh, DefaultProtocolProfile.value)

            finder.start()
            runCurrent()

            assertEquals(NodeSearch(error = AppError.BluetoothOff), finder.search.value)
        }
}
