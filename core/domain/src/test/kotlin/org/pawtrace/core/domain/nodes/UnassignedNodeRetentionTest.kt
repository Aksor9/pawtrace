package org.pawtrace.core.domain.nodes

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.InMemoryGatewayRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours

/** SDD §15.3. */
@OptIn(ExperimentalCoroutinesApi::class)
class UnassignedNodeRetentionTest {
    private val mine = NodeNum(1)
    private val stranger = NodeNum(2)
    private val clock = FakeClock()
    private val nodes = InMemoryNodeRepository()
    private val settings = InMemorySettingsRepository()
    private val gateways =
        InMemoryGatewayRepository(Gateway(GatewayId("mine"), "Mine", GatewayTarget.Ble("AA"), nodeNum = mine))
    private val retention = UnassignedNodeRetention(nodes, gateways, settings, clock)

    private suspend fun heard() = listOf(mine, stranger).forEach { nodes.update(Node(it, lastHeardAt = clock.now())) }

    private suspend fun known() = nodes.nodes.first().map { it.num }

    private fun TestScope.pass(hours: Int) =
        repeat(hours) {
            clock.advanceBy(1.hours)
            advanceTimeBy(1.hours)
            runCurrent()
        }

    @Test
    fun `it forgets other people after the time of the settings, but not the gateways of the user`() =
        runTest {
            heard()
            backgroundScope.launch { retention.run() }
            pass(hours = 24)
            assertEquals(listOf(mine, stranger), known())
            pass(hours = 1)
            assertEquals(listOf(mine), known())
        }

    @Test
    fun `a shorter time counts at once`() =
        runTest {
            heard()
            backgroundScope.launch { retention.run() }
            pass(hours = 3)
            assertEquals(listOf(mine, stranger), known())
            assertEquals(AppResult.Ok(Unit), settings.set(Defaults.RETENTION_UNASSIGNED_NODES_HOURS, 2))
            runCurrent()
            assertEquals(listOf(mine), known())
        }
}
