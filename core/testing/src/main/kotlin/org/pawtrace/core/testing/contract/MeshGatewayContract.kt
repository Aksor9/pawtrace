package org.pawtrace.core.testing.contract

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.PublicKey
import kotlin.test.assertEquals
import kotlin.test.assertIs

private val search = TrackerIntervals(positionSec = 15, gpsSec = 5)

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
                administer(Samples.NODE, CollarOrder.ReadIntervals).assertFails(AppError.NotConnected)
                administer(Samples.NODE, CollarOrder.ChangeIntervals(search)).assertFails(AppError.NotConnected)
                readLocalConfig().assertFails(AppError.NotConnected)
                writeConfig(AdminTarget.Local, changes).assertFails(AppError.NotConnected)
            }
        }
        case("each command can be told apart") { bench ->
            bench.connect().assertOk()
            val first = bench.gateway.requestPosition(Samples.NODE).assertOk()
            val second = bench.gateway.sendText(Samples.NODE, "hi").assertOk()
            val third = bench.gateway.administer(Samples.NODE, CollarOrder.ReadIntervals).assertOk()
            val fourth = bench.gateway.administer(Samples.NODE, CollarOrder.ChangeIntervals(search)).assertOk()
            val all = listOf(first, second, third, fourth)
            assertEquals(List(all.size) { Samples.NODE }, all.map { it.node })
            assertEquals(all.size, all.map { it.id }.toSet().size)
            bench.gateway.disconnect()
        }
        case("the configuration can be read and written") { bench ->
            bench.connect().assertOk()
            bench.gateway.readLocalConfig().assertOk()
            bench.gateway.writeConfig(AdminTarget.Local, changes).assertOk()
            bench.gateway.disconnect()
        }
        case("a node that is only being set up can be configured, and gives no orders") { bench ->
            val info = bench.gateway.connect(bench.target, DefaultProtocolProfile.value, isForSetup = true).assertOk()
            assertEquals(ConnectionState.SettingUp(bench.target, info), bench.gateway.connectionState.value)
            bench.gateway.requestPosition(Samples.NODE).assertFails(AppError.NotConnected)
            bench.gateway.introduce(contact).assertOk()
            bench.gateway.readLocalConfig().assertOk()
            bench.gateway.writeConfig(AdminTarget.Local, changes).assertOk()
            bench.gateway.disconnect()
            bench.gateway.introduce(contact).assertFails(AppError.NotConnected)
        }
    }

private val contact = NodeContact(Samples.NODE, NodeName("Collar", "C"), PublicKey("a".repeat(43) + "="))
