package org.pawtrace.core.mesh.protocol

import org.meshtastic.proto.Channel
import org.meshtastic.proto.Config
import org.meshtastic.proto.NodeInfo
import org.meshtastic.sdk.RadioSessionEvent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.protocol.ProtocolProfile

/** What the gateway says about itself when it connects, and whether the app can work with it (RF-CON-08). */
internal class Handshake(
    val gateway: GatewayInfo,
    val problems: Set<GatewayProblem>,
    val mapper: PacketMapper,
    val nodes: List<NodeInfo>,
) {
    companion object {
        /** Null if the gateway did not say who it is. */
        fun of(
            ready: RadioSessionEvent.Ready,
            profile: ProtocolProfile,
            clock: Clock,
        ): Handshake? {
            val bundle = ready.configBundle
            val number = bundle?.let { nodeNumOrNull(it.myInfo.my_node_num) } ?: return null
            val radio = bundle.configs.firstNotNullOfOrNull { it.lora }
            val firmware = bundle.metadata.firmware_version
            val hashes = channelHashes(ready.channels.orEmpty(), radio)
            return Handshake(
                gateway =
                    GatewayInfo(
                        nodeNum = number,
                        firmware = firmware,
                        hwModel = bundle.metadata.hw_model.nameOrNull(),
                        hasGps = bundle.configs.firstNotNullOfOrNull { it.position }.hasGps(),
                        isFirmwareUntested = isOlder(profile.lastTestedFirmware, firmware),
                        publicChannels = publicChannels(ready.channels.orEmpty()),
                        channelHashes = hashes.values.toSet(),
                        radio = radio?.radioSettings(),
                        contact =
                            ready.nodes.values
                                .find { it.num == bundle.myInfo.my_node_num }
                                ?.contact(),
                        bluetooth =
                            bundle.configs
                                .firstNotNullOfOrNull { it.bluetooth }
                                ?.access(profile)
                                ?.state,
                    ),
                problems = problems(radio, ready.channels, firmware, profile),
                mapper = PacketMapper(number, hashes, profile, clock),
                nodes = ready.nodes.values.toList(),
            )
        }

        /** A gateway with a fixed position says where it was installed, and not where the user is. */
        private fun Config.PositionConfig?.hasGps() =
            this != null && !fixed_position && gps_mode == Config.PositionConfig.GpsMode.ENABLED

        private fun problems(
            radio: Config.LoRaConfig?,
            channels: List<Channel>?,
            firmware: String,
            profile: ProtocolProfile,
        ): Set<GatewayProblem> =
            buildSet {
                if (radio == null ||
                    radio.region == Config.LoRaConfig.RegionCode.UNSET
                ) {
                    add(GatewayProblem.REGION_NOT_SET)
                }
                // If it did not say them, there is nothing to check.
                if (!channels.isNullOrEmpty() && channels.none { it.role == Channel.Role.PRIMARY }) {
                    add(GatewayProblem.NO_CHANNEL)
                }
                if (isOlder(firmware, profile.minFirmware)) add(GatewayProblem.FIRMWARE_TOO_OLD)
            }
    }
}

/** Firmware versions are like `2.7.15.567b8ea`. One that can not be read is not old, only unknown. */
internal fun isOlder(
    firmware: String,
    minimum: String,
): Boolean {
    val installed = numbers(firmware)
    val required = numbers(minimum)
    val different = installed.zip(required).firstOrNull { (a, b) -> a != b }
    return different != null && different.first < different.second
}

private val VERSION = Regex("""^v?(\d+)\.(\d+)\.(\d+)""")

/** Empty if it is not a version. */
private fun numbers(version: String): List<Int> =
    VERSION
        .find(version)
        ?.groupValues
        ?.drop(1)
        ?.map { it.toIntOrNull() ?: Int.MAX_VALUE }
        .orEmpty()
