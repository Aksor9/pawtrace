package org.pawtrace.app.world

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum

/** A phone without a gateway. The real one takes its place in S4-T02. */
internal object NoGateway : MeshGateway {
    override val connectionState: StateFlow<ConnectionState> = MutableStateFlow(ConnectionState.Idle).asStateFlow()

    override val events: Flow<MeshEvent> = emptyFlow()

    override suspend fun connect(
        target: GatewayTarget,
        profile: ProtocolProfile,
    ): AppResult<GatewayInfo> = notConnected

    override suspend fun disconnect() = Unit

    override suspend fun requestPosition(node: NodeNum): AppResult<CommandHandle> = notConnected

    override suspend fun sendText(
        node: NodeNum,
        text: String,
    ): AppResult<CommandHandle> = notConnected

    override suspend fun readLocalConfig(): AppResult<NodeConfiguration> = notConnected

    override suspend fun writeConfig(
        target: AdminTarget,
        changes: ConfigChangeSet,
    ): AppResult<Unit> = notConnected

    private val notConnected = AppResult.Err(AppError.NotConnected)
}
