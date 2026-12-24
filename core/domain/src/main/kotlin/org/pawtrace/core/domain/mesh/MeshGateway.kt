package org.pawtrace.core.domain.mesh

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum

/**
 * The only way to the mesh (SDD §9.1).
 *
 * Every operation but [connect] and [disconnect] fails with [AppError.NotConnected] unless
 * [connectionState] is [ConnectionState.Ready].
 */
public interface MeshGateway {
    public val connectionState: StateFlow<ConnectionState>

    /** What arrives from now on. It has no memory: Room keeps the past (ADR-004). */
    public val events: Flow<MeshEvent>

    /**
     * Replaces a previous connection, and returns how the first attempt ended. If it failed because of
     * something that can solve itself, such as the distance, the gateway goes on trying until [disconnect].
     */
    public suspend fun connect(
        target: GatewayTarget,
        profile: ProtocolProfile,
    ): AppResult<GatewayInfo>

    public suspend fun disconnect()

    public suspend fun requestPosition(node: NodeNum): AppResult<CommandHandle>

    public suspend fun sendText(
        node: NodeNum,
        text: String,
    ): AppResult<CommandHandle>

    public suspend fun readLocalConfig(): AppResult<NodeConfiguration>

    public suspend fun writeConfig(
        target: AdminTarget,
        changes: ConfigChangeSet,
    ): AppResult<Unit>
}
