package org.pawtrace.core.mesh.protocol

import com.squareup.wire.Message
import org.meshtastic.proto.AdminMessage
import org.meshtastic.proto.AdminMessage.ConfigType
import org.meshtastic.proto.AdminMessage.ModuleConfigType
import org.meshtastic.proto.Channel
import org.meshtastic.proto.Config
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.ModuleConfig
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.QueueStatus
import org.meshtastic.proto.Routing
import org.meshtastic.proto.SharedContact
import org.meshtastic.proto.User

/** What a gateway and its mesh answer to the packets of the app. The nodes in [silent] never answer. */
internal class AnsweringMesh {
    val silent = mutableSetOf<Int>()

    /** Instead of doing what it is asked. */
    var refusal: Routing.Error? = null

    /** How many packets more fit in the queue of the gateway. */
    var free = 16

    /** Of the gateway. A node repeats what it does not understand, so the tests can see what was written. */
    val configs = ConfigType.entries.associateWith { Config.Builder().build() }.toMutableMap()
    val modules = ModuleConfigType.entries.associateWith { ModuleConfig.Builder().build() }.toMutableMap()

    /** The ones that are not here are turned off. */
    val channels = mutableMapOf<Int, Channel>()
    val writes = mutableListOf<Message<*, *>>()

    /** Who the gateway says that it is. */
    var owner: User = User.Builder().apply { long_name = "Gateway" }.build()

    /** The nodes that it has been told about. */
    val contacts = mutableListOf<SharedContact>()

    /** The gateway always says that it has taken the packet, and then come the answers. */
    fun answer(packet: MeshPacket): List<FromRadio> {
        val taken = fromRadio { queueStatus = queue(packet.id) }
        return if (packet.to in silent) listOf(taken) else listOf(taken) + reactions(packet)
    }

    private fun reactions(packet: MeshPacket): List<FromRadio> {
        val refused = refusal
        val content = packet.decoded?.takeIf { refused == null }
        val reply =
            when (content?.portnum) {
                PortNum.ADMIN_APP -> {
                    admin(
                        AdminMessage.ADAPTER.decode(content.payload),
                    )?.let { PortNum.ADMIN_APP to it }
                }

                PortNum.POSITION_APP -> {
                    PortNum.POSITION_APP to place(42.65, 0.51)
                }

                else -> {
                    null
                }
            }
        val routing = Routing.Builder().apply { error_reason = refused ?: Routing.Error.NONE }.build()
        return buildList {
            if (packet.want_ack || refused != null) add(reply(packet, PortNum.ROUTING_APP, routing))
            reply?.let { (port, message) -> add(reply(packet, port, message)) }
        }
    }

    private fun admin(request: AdminMessage): AdminMessage? {
        change(request)
        // The numbers of the protocol start at one here.
        val channel = request.get_channel_request?.let { it - 1 }?.let { channels[it] ?: turnedOff(it) }
        val config = request.get_config_request?.let(configs::getValue)
        val module = request.get_module_config_request?.let(modules::getValue)
        val user = if (request.get_owner_request == true) owner else null
        if (listOfNotNull(config, module, channel, user).isEmpty()) return null
        return AdminMessage
            .Builder()
            .apply {
                get_config_response = config
                get_module_config_response = module
                get_channel_response = channel
                get_owner_response = user
            }.build()
    }

    private fun change(request: AdminMessage) {
        request.set_config?.let { configs[it.type] = it }
        request.set_module_config?.let { modules[it.type] = it }
        request.set_channel?.let { channels[it.index] = it }
        request.set_owner?.let { owner = it }
        request.add_contact?.let { contacts += it }
        writes += listOfNotNull(request.set_config, request.set_module_config, request.set_channel, request.set_owner)
    }

    private fun turnedOff(index: Int) = Channel.Builder().apply { this.index = index }.build()

    private fun reply(
        request: MeshPacket,
        port: PortNum,
        message: Message<*, *>,
    ) = fromRadio {
        packet =
            heard(request.to, port, message) {
                to = GATEWAY
                channel = 0
                // Nobody has to believe an administrator without it.
                pki_encrypted = port == PortNum.ADMIN_APP
                decoded = decoded!!.newBuilder().apply { request_id = request.id }.build()
            }
    }

    private fun queue(packet: Int) =
        QueueStatus
            .Builder()
            .apply {
                free = this@AnsweringMesh.free
                maxlen = 16
                mesh_packet_id = packet
            }.build()
}

/** Only the ones that the app changes. */
private val Config.type: ConfigType
    get() =
        when {
            lora != null -> ConfigType.LORA_CONFIG
            device != null -> ConfigType.DEVICE_CONFIG
            security != null -> ConfigType.SECURITY_CONFIG
            bluetooth != null -> ConfigType.BLUETOOTH_CONFIG
            else -> ConfigType.POSITION_CONFIG
        }

private val ModuleConfig.type: ModuleConfigType
    get() = if (telemetry != null) ModuleConfigType.TELEMETRY_CONFIG else ModuleConfigType.EXTNOTIF_CONFIG
