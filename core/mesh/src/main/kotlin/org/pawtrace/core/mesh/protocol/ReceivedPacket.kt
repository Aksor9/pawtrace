package org.pawtrace.core.mesh.protocol

import org.meshtastic.proto.MeshPacket
import org.meshtastic.sdk.firmwareSecondsToInstant
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Reception
import kotlin.time.Instant

/** A packet with its sender, and what can be said of its reception. */
internal class ReceivedPacket(
    val packet: MeshPacket,
    val sender: NodeNum,
    private val isOwn: Boolean,
    now: Instant,
) {
    private val gatewayTime = packet.rx_time?.firmwareSecondsToInstant()?.coerceAtMost(now)

    /**
     * When the gateway received it, which can be long ago: it keeps the last packets while the phone is
     * not there. If its clock is not set, or is ahead, the best answer is now.
     */
    val at: Instant = gatewayTime ?: now

    /**
     * After the handshake, the firmware 2.8 repeats the last packets of each node from its database, as if
     * they came by radio. They are the only ones without a signal, and all that they say is old (REV-04).
     */
    val isHistory: Boolean =
        packet.transport_mechanism == MeshPacket.TransportMechanism.TRANSPORT_LORA && packet.rx_rssi == null

    /** The signal says nothing about the packets of the gateway itself, or that came over the internet. */
    val reception: Reception
        get() =
            when {
                isOwn || isHistory -> {
                    Reception()
                }

                packet.via_mqtt -> {
                    Reception(hopsAway = hopsAway())
                }

                else -> {
                    val hasSignal = packet.rx_rssi != null || packet.rx_snr != 0f
                    Reception(packet.rx_snr.takeIf { hasSignal }, packet.rx_rssi, hopsAway())
                }
            }

    /** What any packet says about its sender. */
    fun node(): Node =
        Node(
            num = sender,
            lastHeardAt = if (isHistory) gatewayTime else at,
            lastSnr = reception.snr,
            lastRssi = reception.rssi,
            hopsAway = reception.hopsAway,
        )

    /** Old firmware does not say with how many hops the packet started. Since 2.5 all of them have a bitfield. */
    private fun hopsAway(): Int? {
        val isKnown = packet.hop_start != 0 || packet.decoded?.bitfield != null
        return (packet.hop_start - packet.hop_limit).takeIf { isKnown && it >= 0 }
    }
}
