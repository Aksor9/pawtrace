package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.command.CommandReport
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.nodes.OwnedCollar
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.CommandRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.time.Instant

private val ORDERS =
    listOf(CommandType.READ_ADMINISTRATORS, CommandType.ADD_ADMINISTRATOR, CommandType.REMOVE_ADMINISTRATOR)

private val BLUETOOTH_ORDERS =
    listOf(CommandType.READ_BLUETOOTH, CommandType.TURN_ON_BLUETOOTH, CommandType.TURN_OFF_BLUETOOTH)

/**
 * Who can change a collar: asks it which gateways it obeys (RF-EXP-05) and how its Bluetooth is (RF-PRV-08), and
 * changes both.
 */
public class CollarAccessControl(
    private val nodes: NodeRepository,
    private val commands: CommandRepository,
    private val scheduler: CommandScheduler,
    private val gateway: MeshGateway,
    private val profile: ProtocolProfile,
) {
    public fun access(collar: NodeNum): Flow<CollarAccess> =
        combine(
            people(collar),
            own(),
            request(collar),
            saidAt(collar, ORDERS),
            bluetooth(collar),
        ) { people, own, request, saidAt, bluetooth ->
            val keys = people.obeyed[collar]
            CollarAccess(
                collar = people.nodes.nameOf(collar) ?: collar.userId,
                limit = profile.maxAdminKeys,
                administrators = keys?.map { people.administrator(it, own) },
                saidAt = saidAt.takeIf { keys != null },
                owner = people.owner,
                own = own,
                candidates = people.others.filter { it.publicKey !in keys.orEmpty() },
                request = request,
                bluetooth = bluetooth.first,
                bluetoothSaidAt = bluetooth.second,
            )
        }.distinctUntilChanged()

    public suspend fun ask(collar: NodeNum): AppResult<Unit> =
        scheduler.submit(collar, CommandType.READ_ADMINISTRATORS).map { }

    /** From then on, whoever has the node with this [key] can change the collar as this phone. */
    public suspend fun add(
        collar: NodeNum,
        key: PublicKey,
    ): AppResult<Unit> = scheduler.submit(collar, CommandType.ADD_ADMINISTRATOR, key = key).map { }

    public suspend fun remove(
        collar: NodeNum,
        key: PublicKey,
    ): AppResult<Unit> = scheduler.submit(collar, CommandType.REMOVE_ADMINISTRATOR, key = key).map { }

    public suspend fun askBluetooth(collar: NodeNum): AppResult<Unit> =
        scheduler.submit(collar, CommandType.READ_BLUETOOTH).map { }

    /** While it is on, the collar has a PIN of its own. While it is off, it only obeys by radio and by cable. */
    public suspend fun turnBluetooth(
        collar: NodeNum,
        isOn: Boolean,
    ): AppResult<Unit> =
        scheduler
            .submit(collar, if (isOn) CommandType.TURN_ON_BLUETOOTH else CommandType.TURN_OFF_BLUETOOTH)
            .map { }

    private fun people(collar: NodeNum): Flow<People> =
        combine(nodes.nodes, nodes.assignments, nodes.collars, nodes.administrators) { all, worn, owned, obeyed ->
            val collars = worn.filter { it.isActive }.map { it.nodeNum } + owned.map { it.node } + collar
            val others = all.filter { it.publicKey != null && !it.hidden && it.num !in collars }
            People(
                nodes = all,
                others = others.sortedByDescending { it.lastHeardAt ?: Instant.DISTANT_PAST },
                contacts = owned.map(OwnedCollar::owner),
                owner = owned.find { it.node == collar }?.owner,
                obeyed = obeyed,
            )
        }

    private fun own(): Flow<NodeContact?> =
        gateway.connectionState
            .map { (it as? ConnectionState.Ready)?.gateway?.contact }
            .distinctUntilChanged()

    private fun request(collar: NodeNum): Flow<CommandReport?> =
        combine(commands.latest(collar), scheduler.waits) { latest, waits ->
            val last = latest.filter { it.type in ORDERS + BLUETOOTH_ORDERS }.maxByOrNull { it.queuedAt }
            last?.let { CommandReport(it, waits[it.id]) }
        }

    private fun bluetooth(collar: NodeNum): Flow<Pair<BluetoothState?, Instant?>> =
        combine(nodes.bluetooth.map { it[collar] }, saidAt(collar, BLUETOOTH_ORDERS), ::Pair)

    private fun saidAt(
        collar: NodeNum,
        orders: List<CommandType>,
    ): Flow<Instant?> =
        combine(orders.map { commands.lastAnswerAt(collar, it) }) { all -> all.filterNotNull().maxOrNull() }

    private class People(
        val nodes: List<Node>,
        /** Those that nobody wears. */
        val others: List<Node>,
        /** Gateways that the phone may have never heard. */
        val contacts: List<NodeContact>,
        val owner: NodeContact?,
        val obeyed: Map<NodeNum, Set<PublicKey>>,
    ) {
        fun administrator(
            key: PublicKey,
            own: NodeContact?,
        ): Administrator {
            val known = nodes.find { it.publicKey == key }
            val contact = (listOfNotNull(own) + contacts).find { it.publicKey == key }
            return Administrator(
                key,
                known?.num ?: contact?.node,
                known?.displayName ?: contact?.name?.long,
                isMine = key == own?.publicKey,
                isOwner = key == owner?.publicKey,
            )
        }
    }
}

private fun List<Node>.nameOf(num: NodeNum): String? = find { it.num == num }?.displayName
