package org.pawtrace.core.testing.contract

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.NodeConfiguration
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

private val changes = ConfigChangeSet(NodeConfiguration(positionBroadcastSec = 30))

public val MeshGatewayContract: PortContract<MeshGatewayBench> =
    PortContract {
        case("is ready after connecting and idle after disconnecting") { bench ->
            assertEquals(ConnectionState.Idle, bench.gateway.connectionState.value)
            val info = bench.connect().assertOk()
            val ready = assertIs<ConnectionState.Ready>(bench.gateway.connectionState.value)
            assertEquals(ConnectionState.Ready(bench.target, info), ready)
            bench.gateway.disconnect()
            assertEquals(ConnectionState.Idle, bench.gateway.connectionState.value)
        }
        case("nothing can be sent without a connection") { bench ->
            with(bench.gateway) {
                requestPosition(Samples.NODE).assertFails(AppError.NotConnected)
                sendText(Samples.NODE, "hi").assertFails(AppError.NotConnected)
                readLocalConfig().assertFails(AppError.NotConnected)
                writeConfig(AdminTarget.Local, changes).assertFails(AppError.NotConnected)
            }
        }
        case("each command can be told apart") { bench ->
            bench.connect().assertOk()
            val first = bench.gateway.requestPosition(Samples.NODE).assertOk()
            val second = bench.gateway.sendText(Samples.NODE, "hi").assertOk()
            assertEquals(listOf(Samples.NODE, Samples.NODE), listOf(first.node, second.node))
            assertNotEquals(first.id, second.id)
            bench.gateway.disconnect()
        }
        case("the configuration can be read and written") { bench ->
            bench.connect().assertOk()
            bench.gateway.readLocalConfig().assertOk()
            bench.gateway.writeConfig(AdminTarget.Local, changes).assertOk()
            bench.gateway.disconnect()
        }
    }
