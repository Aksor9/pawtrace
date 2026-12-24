package org.pawtrace.app.world

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import kotlin.test.assertEquals

class NoGatewayTest {
    private val node = NodeNum(1001)

    @Test
    fun `without a gateway everything says so`() =
        runTest {
            with(NoGateway) {
                val answers =
                    listOf(
                        connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value),
                        requestPosition(node),
                        sendText(node, "hello"),
                        readLocalConfig(),
                        writeConfig(AdminTarget.Local, ConfigChangeSet(NodeConfiguration(gpsUpdateSec = 30))),
                    )
                disconnect()
                assertEquals(setOf<AppResult<Any>>(AppResult.Err(AppError.NotConnected)), answers.toSet())
                assertEquals(ConnectionState.Idle, connectionState.value)
                assertEquals(emptyList(), events.toList())
            }
        }
}
