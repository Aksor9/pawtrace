package org.pawtrace.core.mesh.transport

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import org.meshtastic.sdk.TransportIdentity
import org.meshtastic.sdk.TransportSpec
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget

/** Chooses how to reach each gateway. */
internal class Transports(
    context: Context,
    logger: Logger,
    private val io: CoroutineDispatcher,
) {
    private val bluetooth = PhoneBluetooth(context, logger)

    /** Null if the app can not reach this kind of gateway yet. */
    fun create(
        target: GatewayTarget,
        profile: ProtocolProfile,
    ): ProfileTransport? =
        when (target) {
            is GatewayTarget.Ble -> bluetooth(target, profile)
            is GatewayTarget.Tcp -> tcp(target, profile)
            is GatewayTarget.Usb, is GatewayTarget.Simulated -> null
        }

    private fun bluetooth(
        target: GatewayTarget.Ble,
        profile: ProtocolProfile,
    ) = ProfileTransport(
        identity = TransportIdentity.of(TransportSpec.Ble(target.address)),
        linkDropsOnRestartCommands = true,
        profile = profile,
        newLink = { BleLink(profile) { events -> bluetooth.connect(target.address, profile, events) } },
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
