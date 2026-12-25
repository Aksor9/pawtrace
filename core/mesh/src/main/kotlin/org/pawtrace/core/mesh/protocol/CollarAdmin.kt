package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.flow.mapNotNull
import okio.ByteString.Companion.decodeBase64
import org.meshtastic.proto.AdminMessage.ConfigType
import org.meshtastic.proto.Config
import org.meshtastic.proto.Config.BluetoothConfig
import org.meshtastic.proto.Config.PositionConfig
import org.meshtastic.proto.Config.SecurityConfig
import org.meshtastic.sdk.MeshtasticException
import org.meshtastic.sdk.RadioClient
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.NodeNum
import kotlin.time.Duration

/**
 * What a collar does for its administrators, asked through the mesh (SDD §9.8). The collar must have the key of
 * the gateway among theirs, and the engine of the SDK encrypts and signs for it.
 *
 * @param timeout how long to wait for each answer.
 */
internal class CollarAdmin(
    client: RadioClient,
    private val node: NodeNum,
    timeout: Duration,
    private val profile: ProtocolProfile,
) {
    private val configs = CollarConfigs(client, node, timeout)

    /** What it says, if it does it. */
    suspend fun carryOut(order: CollarOrder): AppResult<MeshEvent> =
        try {
            when (order) {
                is CollarOrder.ReadIntervals -> readPosition().map { it.report() }
                is CollarOrder.ChangeIntervals -> change(order).map { it.report() }
                is CollarOrder.ReadAdministrators -> readSecurity().map { it.report() }
                is CollarOrder.ChangeAdministrators -> change(order).map { it.report() }
                is CollarOrder.ReadBluetooth -> readBluetooth().map { it.report() }
                is CollarOrder.ChangeBluetooth -> change(order).map { it.report() }
            }
        } catch (_: MeshtasticException.NotConnected) {
            AppResult.Err(AppError.NotConnected)
        }

    private suspend fun readPosition() = configs.ask(ConfigType.POSITION_CONFIG) { it.position }

    /**
     * Only the intervals change, and only if the order can replace the ones that the collar has now. The collar
     * restarts to use them, so if it already has them nothing is written.
     */
    private suspend fun change(order: CollarOrder.ChangeIntervals): AppResult<PositionConfig> =
        readPosition().flatMap { before ->
            val wanted = before.newBuilder()
            wanted.position_broadcast_secs = order.intervals.positionSec
            wanted.gps_update_interval = order.intervals.gpsSec
            val after = wanted.build()
            if (after == before || !order.canReplace(before.intervals)) {
                AppResult.Ok(before)
            } else {
                configs.write(Config.Builder().apply { position = after }.build()).map { after }
            }
        }

    /** Up to the firmware 2.7 it has the private key of the collar, so nobody else can see it. */
    private suspend fun readSecurity() = configs.ask(ConfigType.SECURITY_CONFIG) { it.security }

    /**
     * The rest goes back as it came, with the private key of the collar if it says it: without it, the firmware
     * up to 2.7 makes another one. The one of 2.8 never says it, and keeps the one that it has (SDD §9.9).
     */
    private suspend fun change(order: CollarOrder.ChangeAdministrators): AppResult<SecurityConfig> =
        readSecurity().flatMap { before ->
            order.change(before.administrators).flatMap { keys ->
                if (keys == before.administrators) {
                    AppResult.Ok(before)
                } else {
                    val wanted = before.newBuilder()
                    wanted.admin_key = keys.mapNotNull { it.base64.decodeBase64() }
                    val after = wanted.build()
                    configs.write(Config.Builder().apply { security = after }.build()).map { after }
                }
            }
        }

    private suspend fun readBluetooth() = configs.ask(ConfigType.BLUETOOTH_CONFIG) { it.bluetooth }

    private suspend fun change(order: CollarOrder.ChangeBluetooth): AppResult<BluetoothConfig> =
        readBluetooth().flatMap { before ->
            val now = before.access(profile)
            val wanted = order.change(now)
            if (wanted == now) {
                AppResult.Ok(before)
            } else {
                val after = before.with(wanted)
                configs.write(Config.Builder().apply { bluetooth = after }.build()).map { after }
            }
        }

    private fun PositionConfig.report() =
        MeshEvent.IntervalsReported(node, intervals, hasSmartBroadcast = position_broadcast_smart_enabled)

    private fun BluetoothConfig.report() = MeshEvent.BluetoothReported(node, access(profile))

    private fun SecurityConfig.report() = MeshEvent.AdministratorsReported(node, administrators)
}
