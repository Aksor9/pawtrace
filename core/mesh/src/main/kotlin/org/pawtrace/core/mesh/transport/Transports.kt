package org.pawtrace.core.mesh.transport

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.meshtastic.sdk.TransportIdentity
import org.meshtastic.sdk.TransportSpec
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodePins
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import kotlin.time.Duration

/** Chooses how to reach each gateway. */
internal class Transports(
    context: Context,
    logger: Logger,
    private val io: CoroutineDispatcher,
    pins: NodePins,
) : Phone {
    private val bluetooth = PhoneBluetooth(context, logger)
    private val localNetwork = LocalNetwork(context)
    private val scanner = PhoneScanner(context)
    private val keys = PairingKeys(pins)

    override fun search(
        profile: ProtocolProfile,
        limit: Duration,
    ): Flow<AppResult<List<NearbyGateway>>> = scanner.search(profile, limit)

    override fun transport(
        target: GatewayTarget,
        profile: ProtocolProfile,
    ): ProfileTransport? =
        when (target) {
            is GatewayTarget.Ble -> bluetooth(target, profile)
            is GatewayTarget.Tcp -> tcp(target, profile)
            is GatewayTarget.Usb, is GatewayTarget.Simulated -> null
        }

    override fun blocker(target: GatewayTarget): Flow<ConnectionFailure?> =
        when (target) {
            is GatewayTarget.Ble -> bluetooth.blocker()
            is GatewayTarget.Tcp -> localNetwork.blocker()
            is GatewayTarget.Usb, is GatewayTarget.Simulated -> MutableStateFlow(null)
        }

    private fun bluetooth(
        target: GatewayTarget.Ble,
        profile: ProtocolProfile,
    ) = ProfileTransport(
        identity = TransportIdentity.of(TransportSpec.Ble(target.address)),
        linkDropsOnRestartCommands = true,
        profile = profile,
        newLink = {
            BleLink(profile, keys.of(target.address)) { events, pin ->
                bluetooth.connect(target.address, profile, events, pin)
            }
        },
    )

    private fun tcp(
        target: GatewayTarget.Tcp,
        profile: ProtocolProfile,
    ) = ProfileTransport(
        identity = TransportIdentity.of(TransportSpec.Tcp(target.host, target.port)),
        linkDropsOnRestartCommands = false,
        profile = profile,
        newLink = { TcpLink(target, profile, io) },
    )
}
