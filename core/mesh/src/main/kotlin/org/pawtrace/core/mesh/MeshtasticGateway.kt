package org.pawtrace.core.mesh

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import org.meshtastic.sdk.RadioClient
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.diagnostics.PacketRecord
import org.pawtrace.core.domain.diagnostics.TrafficCapture
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodePins
import org.pawtrace.core.domain.mesh.configurable
import org.pawtrace.core.domain.mesh.meshEvents
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.mesh.protocol.CaptureRecorder
import org.pawtrace.core.mesh.protocol.MeshCommands
import org.pawtrace.core.mesh.protocol.MeshSession
import org.pawtrace.core.mesh.protocol.NodeAdmin
import org.pawtrace.core.mesh.protocol.PacketWatch
import org.pawtrace.core.mesh.protocol.id
import org.pawtrace.core.mesh.transport.Phone
import org.pawtrace.core.mesh.transport.Transports
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * A real node with the firmware of Meshtastic, over Bluetooth or the local network.
 *
 * @param scope where the connection lives. It has to last longer than any screen.
 */
public class MeshtasticGateway internal constructor(
    scope: CoroutineScope,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val logger: Logger,
    private val phone: Phone,
) : MeshGateway {
    public constructor(
        context: Context,
        scope: CoroutineScope,
        settings: SettingsRepository,
        clock: Clock,
        logger: Logger,
        io: CoroutineDispatcher,
        pins: NodePins,
    ) : this(scope, settings, clock, logger, Transports(context, logger, io, pins))

    /** That of the node which is connected. */
    @Volatile
    private var profile: ProtocolProfile = DefaultProtocolProfile.value

    private val received = meshEvents()
    private val connection = ConnectionManager(scope, phone, settings, logger, received::emit)
    private val commands = MeshCommands(scope, received::emit)
    private val recorder = CaptureRecorder(clock, settings)
    private val watch = PacketWatch(clock)

    /** Of what the nodes send, for the diagnostics. */
    public val capture: TrafficCapture = recorder

    /** Those that come and go, for the diagnostics. */
    public val packets: Flow<PacketRecord> = watch.packets

    override val connectionState: StateFlow<ConnectionState> = connection.state

    override val events: Flow<MeshEvent> = received.asSharedFlow()

    override fun search(profile: ProtocolProfile): Flow<AppResult<List<NearbyGateway>>> =
        flow {
            val limit = settings.settings.first()[Defaults.CONN_SCAN_TIMEOUT_SEC].seconds
            emitAll(phone.search(profile, limit))
        }.onStart { connection.showSearch(isRunning = true) }
            .onCompletion { connection.showSearch(isRunning = false) }

    /** It returns when the first attempt ends, and goes on trying if it can still work. */
    override suspend fun connect(
        target: GatewayTarget,
        profile: ProtocolProfile,
        isForSetup: Boolean,
    ): AppResult<GatewayInfo> {
        val transport = phone.transport(target, profile) ?: return AppResult.Err(AppError.InvalidInput("target"))
        val taps = listOf(recorder, watch)
        this.profile = profile
        return connection.connect(target, isForSetup) { MeshSession(transport, profile, clock, logger, taps) }
    }

    override suspend fun disconnect(): Unit = connection.disconnect()

    override suspend fun requestPosition(node: NodeNum): AppResult<CommandHandle> =
        ask(node) { client, timeout -> commands.requestPosition(client, node, timeout) }

    override suspend fun administer(
        node: NodeNum,
        order: CollarOrder,
    ): AppResult<CommandHandle> =
        ask(node) { client, timeout -> commands.administer(client, node, timeout, profile, order) }

    /** Only for the other nodes, and as long as the user is willing to wait. */
    private suspend fun ask(
        node: NodeNum,
        action: (RadioClient, Duration) -> AppResult<CommandHandle>,
    ): AppResult<CommandHandle> =
        connection.use(ConnectionState::ready) { client, gateway ->
            if (node == gateway.nodeNum) {
                AppResult.Err(AppError.InvalidInput("node"))
            } else {
                action(client, settings.settings.first()[Defaults.CMD_TIMEOUT_SEC].seconds)
            }
        }

    override suspend fun sendText(
        node: NodeNum,
        text: String,
    ): AppResult<CommandHandle> =
        connection.use(ConnectionState::ready) { client, _ -> commands.sendText(client, node, text) }

    override suspend fun readLocalConfig(): AppResult<NodeConfiguration> =
        connection.use(ConnectionState::configurable) { client, _ -> NodeAdmin(client.admin, profile).read() }

    override suspend fun writeConfig(
        target: AdminTarget,
        changes: ConfigChangeSet,
    ): AppResult<Unit> =
        when (target) {
            AdminTarget.Local -> {
                connection.use(ConnectionState::configurable) { client, _ ->
                    NodeAdmin(client.admin, profile).write(changes.values)
                }
            }

            is AdminTarget.Remote -> {
                connection.use(ConnectionState::ready) { client, _ ->
                    NodeAdmin(client.admin.forNode(target.node.id), profile).write(changes.values)
                }
            }
        }

    override suspend fun introduce(contact: NodeContact): AppResult<Unit> =
        connection.use(
            ConnectionState::configurable,
        ) { client, _ -> NodeAdmin(client.admin, profile).introduce(contact) }
}

/** @param node the connected one, if it can do what is asked. */
private suspend fun <T> ConnectionManager.use(
    node: (ConnectionState) -> GatewayInfo?,
    action: suspend (RadioClient, GatewayInfo) -> AppResult<T>,
): AppResult<T> {
    val connected = node(state.value)
    val sender = client
    return if (connected == null || sender == null) {
        AppResult.Err(AppError.NotConnected)
    } else {
        action(sender, connected)
    }
}

private val ConnectionState.ready: GatewayInfo? get() = (this as? ConnectionState.Ready)?.gateway
