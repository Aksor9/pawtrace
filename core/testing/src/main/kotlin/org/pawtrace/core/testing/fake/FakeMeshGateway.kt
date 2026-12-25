package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.mesh.configurable
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum

/** A gateway that does what the test says. Its commands are remembered and never answered. */
public class FakeMeshGateway(
    /** Outcome of the next [connect]. */
    public var connectResult: AppResult<GatewayInfo> = AppResult.Ok(GatewayInfo(NodeNum(1), "2.7.0")),
    /** That of the connected node. What is written changes it, but the node does not restart. */
    public var localConfig: NodeConfiguration = NodeConfiguration(),
) : MeshGateway {
    private var lastCommand = 0L

    /** A test can also put the state that it needs. */
    override val connectionState: MutableStateFlow<ConnectionState> = MutableStateFlow(ConnectionState.Idle)

    override val events: MutableSharedFlow<MeshEvent> = MutableSharedFlow()

    public val positionRequests: MutableList<NodeNum> = mutableListOf()

    public val orders: MutableList<Pair<NodeNum, CollarOrder>> = mutableListOf()

    public val intervalReads: List<NodeNum>
        get() = orders.filter { (_, order) -> order is CollarOrder.ReadIntervals }.map { it.first }

    public val intervalChanges: List<Pair<NodeNum, TrackerIntervals>>
        get() =
            orders.mapNotNull { (node, order) ->
                (order as? CollarOrder.ChangeIntervals)?.let { node to it.intervals }
            }

    public val texts: MutableList<Pair<NodeNum, String>> = mutableListOf()

    public val configChanges: MutableList<Pair<AdminTarget, ConfigChangeSet>> = mutableListOf()

    public val introductions: MutableList<NodeContact> = mutableListOf()

    /** Why the next operations with the configuration fail, or `null` if they work. */
    public var configFailure: AppError? = null

    /** What [search] finds, now and later. As it says nothing of time, the search never ends by itself. */
    public val searchResults: MutableStateFlow<AppResult<List<NearbyGateway>>> =
        MutableStateFlow(AppResult.Ok(emptyList()))

    override fun search(profile: ProtocolProfile): Flow<AppResult<List<NearbyGateway>>> = searchResults

    override suspend fun connect(
        target: GatewayTarget,
        profile: ProtocolProfile,
        isForSetup: Boolean,
    ): AppResult<GatewayInfo> {
        val result = connectResult
        connectionState.value =
            when (result) {
                is AppResult.Err -> ConnectionState.Idle
                is AppResult.Ok if isForSetup -> ConnectionState.SettingUp(target, result.value)
                is AppResult.Ok -> ConnectionState.Ready(target, result.value)
            }
        return result
    }

    override suspend fun disconnect() {
        connectionState.value = ConnectionState.Idle
    }

    override suspend fun requestPosition(node: NodeNum): AppResult<CommandHandle> =
        whenReady {
            positionRequests += node
            nextHandle(node)
        }

    override suspend fun sendText(
        node: NodeNum,
        text: String,
    ): AppResult<CommandHandle> =
        whenReady {
            texts += node to text
            nextHandle(node)
        }

    override suspend fun administer(
        node: NodeNum,
        order: CollarOrder,
    ): AppResult<CommandHandle> =
        whenReady {
            orders += node to order
            nextHandle(node)
        }

    override suspend fun readLocalConfig(): AppResult<NodeConfiguration> = whenConfigurable { localConfig }

    override suspend fun writeConfig(
        target: AdminTarget,
        changes: ConfigChangeSet,
    ): AppResult<Unit> =
        whenConfigurable {
            configChanges += target to changes
            if (target is AdminTarget.Local) localConfig = localConfig.updatedWith(changes.values)
        }

    override suspend fun introduce(contact: NodeContact): AppResult<Unit> =
        whenConfigurable { introductions += contact }

    private fun nextHandle(node: NodeNum) = CommandHandle(CommandId(++lastCommand), node)
}

private fun <T> FakeMeshGateway.whenReady(action: () -> T): AppResult<T> =
    if (connectionState.value is ConnectionState.Ready) {
        AppResult.Ok(action())
    } else {
        AppResult.Err(AppError.NotConnected)
    }

private fun <T> FakeMeshGateway.whenConfigurable(action: () -> T): AppResult<T> {
    val failure = configFailure
    return when {
        connectionState.value.configurable == null -> AppResult.Err(AppError.NotConnected)
        failure != null -> AppResult.Err(failure)
        else -> AppResult.Ok(action())
    }
}
