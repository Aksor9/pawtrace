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
 * Every operation but [search], [connect] and [disconnect] fails with [AppError.NotConnected] unless
 * [connectionState] is [ConnectionState.Ready]. Those that only talk to the connected node also work while it
 * is [configurable].
 */
public interface MeshGateway {
    public val connectionState: StateFlow<ConnectionState>

    /** What arrives from now on. It has no memory: Room keeps the past (ADR-004). */
    public val events: Flow<MeshEvent>

    /**
     * The gateways that the phone hears now, each time that there is something new (RF-CON-01). It ends by
     * itself after `conn.scanTimeoutSec`, or with an error if the phone can not listen.
     */
    public fun search(profile: ProtocolProfile): Flow<AppResult<List<NearbyGateway>>>

    /**
     * Replaces a previous connection, and returns how the first attempt ended. If it failed because of
     * something that can solve itself, such as the distance, the gateway goes on trying until [disconnect].
     *
     * @param isForSetup only to configure this node: it ends in [ConnectionState.SettingUp].
     */
    public suspend fun connect(
        target: GatewayTarget,
        profile: ProtocolProfile,
        isForSetup: Boolean = false,
    ): AppResult<GatewayInfo>

    public suspend fun disconnect()

    public suspend fun requestPosition(node: NodeNum): AppResult<CommandHandle>

    public suspend fun sendText(
        node: NodeNum,
        text: String,
    ): AppResult<CommandHandle>

    /**
     * Asks a collar that trusts the gateway how often it works. What it says arrives as
     * [MeshEvent.IntervalsReported], before the command is answered.
     */
    public suspend fun readIntervals(node: NodeNum): AppResult<CommandHandle>

    /**
     * Makes a collar work with these [intervals], and nothing else of it changes. If it already does, nothing
     * is sent. Once it has accepted them, they arrive as [MeshEvent.IntervalsReported].
     */
    public suspend fun changeIntervals(
        node: NodeNum,
        intervals: TrackerIntervals,
    ): AppResult<CommandHandle>

    public suspend fun readLocalConfig(): AppResult<NodeConfiguration>

    public suspend fun writeConfig(
        target: AdminTarget,
        changes: ConfigChangeSet,
    ): AppResult<Unit>

    /**
     * Tells the connected node how to talk to another one. Without it they wait until they introduce themselves
     * through the mesh, which can take ten minutes (SDD §9.8).
     */
    public suspend fun introduce(contact: NodeContact): AppResult<Unit>
}
