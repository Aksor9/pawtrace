package org.pawtrace.core.mesh.protocol

import okio.ByteString
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config
import org.meshtastic.proto.DeviceMetadata
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.ModuleConfig
import org.meshtastic.proto.MyNodeInfo
import org.meshtastic.proto.NodeInfo
import org.meshtastic.proto.QueueStatus

/**
 * What a capture may keep of a message, or null if nothing. The other way around would not be safe: a
 * field that is new in the protocol can be a secret, so only what is listed here stays. The keys, the PIN
 * and the passwords disappear, and also the names, the texts and the places of everybody (P8).
 *
 * `redact` is here only for what it does with the fields that this version of the protocol does not know:
 * it forgets them. It does not work with the messages that hold one of several contents, because it leaves
 * them empty, so those are always written again.
 */
internal fun FromRadio.withoutSecrets(): FromRadio? =
    FromRadio
        .Builder()
        .apply {
            my_info = this@withoutSecrets.my_info?.safe()
            node_info = this@withoutSecrets.node_info?.safe()
            config = this@withoutSecrets.config?.safe()
            moduleConfig = this@withoutSecrets.moduleConfig?.safe()
            channel = this@withoutSecrets.channel?.safe()
            metadata = this@withoutSecrets.metadata?.safe()
            packet = this@withoutSecrets.packet?.safe()
            queueStatus = this@withoutSecrets.queueStatus?.let(QueueStatus.ADAPTER::redact)
            config_complete_id = this@withoutSecrets.config_complete_id
            rebooted = this@withoutSecrets.rebooted
        }.build()
        .takeIf { it != FromRadio.Builder().build() }
        ?.newBuilder()
        ?.also { it.id = id }
        ?.build()

private fun MyNodeInfo.safe() =
    MyNodeInfo.ADAPTER
        .redact(this)
        .newBuilder()
        .apply { device_id = ByteString.EMPTY }
        .build()

private fun DeviceMetadata.safe() =
    DeviceMetadata.ADAPTER
        .redact(this)
        .newBuilder()
        .apply { ble_address = "" }
        .build()

private fun NodeInfo.safe() =
    NodeInfo.ADAPTER
        .redact(this)
        .newBuilder()
        .apply {
            user = this@safe.user?.safe()
            position = this@safe.position?.safe()
        }.build()

/** The settings that the app reads. The others have the PIN, the keys and the networks of the node. */
private fun Config.safe(): Config? =
    Config
        .Builder()
        .apply {
            device = this@safe.device?.let(Config.DeviceConfig.ADAPTER::redact)
            position = this@safe.position?.let(Config.PositionConfig.ADAPTER::redact)
            power = this@safe.power?.let(Config.PowerConfig.ADAPTER::redact)
            display = this@safe.display?.let(Config.DisplayConfig.ADAPTER::redact)
            lora = this@safe.lora?.let(Config.LoRaConfig.ADAPTER::redact)
        }.build()
        .takeIf { it != Config.Builder().build() }

private fun ModuleConfig.safe(): ModuleConfig? =
    ModuleConfig
        .Builder()
        .apply {
            telemetry = this@safe.telemetry?.let(ModuleConfig.TelemetryConfig.ADAPTER::redact)
            external_notification =
                this@safe.external_notification?.let(ModuleConfig.ExternalNotificationConfig.ADAPTER::redact)
        }.build()
        .takeIf { it != ModuleConfig.Builder().build() }

private fun Channel.safe() =
    Channel.ADAPTER
        .redact(this)
        .newBuilder()
        .apply { settings = this@safe.settings?.safe(index) }
        .build()

/** The length of the key says which kind of channel it is, and one byte is a key that everyone knows. */
private fun ChannelSettings.safe(index: Int) =
    ChannelSettings.ADAPTER
        .redact(this)
        .newBuilder()
        .apply {
            if (this@safe.name.isNotEmpty()) name = "channel $index"
            if (this@safe.psk.size > 1) psk = this@safe.psk.blank()
        }.build()
