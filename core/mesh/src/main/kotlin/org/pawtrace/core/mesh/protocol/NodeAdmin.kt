package org.pawtrace.core.mesh.protocol

import okio.ByteString.Companion.decodeBase64
import org.meshtastic.proto.AdminMessage.ConfigType
import org.meshtastic.proto.AdminMessage.ModuleConfigType
import org.meshtastic.proto.Config
import org.meshtastic.proto.Config.BluetoothConfig
import org.meshtastic.proto.Config.DeviceConfig
import org.meshtastic.proto.Config.PositionConfig
import org.meshtastic.proto.Config.SecurityConfig
import org.meshtastic.proto.ModuleConfig
import org.meshtastic.proto.ModuleConfig.ExternalNotificationConfig
import org.meshtastic.proto.ModuleConfig.TelemetryConfig
import org.meshtastic.proto.Routing
import org.meshtastic.proto.SharedContact
import org.meshtastic.proto.User
import org.meshtastic.sdk.AdminApi
import org.meshtastic.sdk.AdminBatchScope
import org.meshtastic.sdk.AdminResultException
import org.meshtastic.sdk.SendFailure
import org.meshtastic.sdk.getOrThrow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.PublicKey

/**
 * The configuration of the gateway, or of a node that trusts it (SDD §9.5). The engine of the SDK takes
 * care of the session keys.
 */
internal class NodeAdmin(
    private val admin: AdminApi,
    private val profile: ProtocolProfile,
) {
    suspend fun read(): AppResult<NodeConfiguration> =
        answer {
            val position = admin.getConfig(ConfigType.POSITION_CONFIG).getOrThrow().position
            val radio = admin.getConfig(ConfigType.LORA_CONFIG).getOrThrow().lora
            val channels = admin.listChannels().getOrThrow()
            val bell = admin.getModuleConfig(ModuleConfigType.EXTNOTIF_CONFIG).getOrThrow().external_notification
            NodeConfiguration(
                region = radio?.regionName(),
                radioPreset = radio?.radioPreset(),
                frequencySlot = radio?.frequencySlot(),
                mainChannel = mainChannelOf(channels, radio),
                positionInOtherChannels = hasPositionInOthers(channels),
                name = admin.getOwner().getOrThrow().name(),
                administrators =
                    admin
                        .getConfig(ConfigType.SECURITY_CONFIG)
                        .getOrThrow()
                        .security
                        ?.administrators,
                role =
                    admin
                        .getConfig(
                            ConfigType.DEVICE_CONFIG,
                        ).getOrThrow()
                        .device
                        ?.let { nodeRoleOrNull(it.role.name) },
                positionBroadcastSec = position?.position_broadcast_secs?.unsigned,
                gpsUpdateSec = position?.gps_update_interval?.unsigned,
                smartBroadcast = position?.position_broadcast_smart_enabled,
                positionFlags = position?.let { flagsOf(it.position_flags) },
                deviceTelemetrySec =
                    admin
                        .getModuleConfig(ModuleConfigType.TELEMETRY_CONFIG)
                        .getOrThrow()
                        .telemetry
                        ?.device_update_interval
                        ?.unsigned,
                externalNotificationBell = bell?.let { it.enabled && it.alert_bell_buzzer },
                bluetooth =
                    admin
                        .getConfig(ConfigType.BLUETOOTH_CONFIG)
                        .getOrThrow()
                        .bluetooth
                        ?.access(profile),
            )
        }

    /** All the changes, or none if the node does not answer before saving them. */
    suspend fun write(changes: NodeConfiguration): AppResult<Unit> {
        if (changes.region?.let(::regionOrNull) == null && changes.region != null) {
            return AppResult.Err(AppError.InvalidInput("region"))
        }
        return answer {
            val owner = changes.name?.let { name -> admin.getOwner().getOrThrow().with(name) }
            admin.batch {
                // The region goes first: with it, the firmware makes the keys of a new node.
                changeRadio(changes)
                changes.administrators?.let { changeAdministrators(it) }
                owner?.let { setOwner(it) }
                changeChannels(changes)
                changes.role?.let { changeDevice { role = DeviceConfig.Role.valueOf(it.name) } }
                changePosition(changes)
                changes.deviceTelemetrySec?.let { changeTelemetry { device_update_interval = it } }
                changes.externalNotificationBell?.let { changeBell(it) }
                changes.bluetooth?.let { changeBluetooth(it) }
            }
        }
    }

    /** The node trusts what who is connected to it says, so nobody can change this key through the mesh. */
    suspend fun introduce(contact: NodeContact): AppResult<Unit> {
        val key = contact.publicKey.base64.decodeBase64()
        if (key == null) return AppResult.Err(AppError.InvalidInput("key"))
        val described =
            User
                .Builder()
                .apply {
                    id = contact.node.userId
                    long_name = contact.name.long
                    short_name = contact.name.short
                    public_key = key
                }.build()
        val shared =
            SharedContact
                .Builder()
                .apply {
                    node_num = contact.node.value.toInt()
                    user = described
                    manually_verified = true
                }.build()
        return answer { admin.addContact(shared).getOrThrow() }
    }

    private fun User.with(name: NodeName): User =
        newBuilder()
            .apply {
                long_name = name.long
                short_name = name.short
            }.build()

    /** The rest, with the private key of the node, goes back as it came. */
    private suspend fun AdminBatchScope.changeAdministrators(keys: Set<PublicKey>) {
        val before = getConfig(ConfigType.SECURITY_CONFIG).security ?: SecurityConfig.Builder().build()
        val after = before.newBuilder().apply { admin_key = keys.mapNotNull { it.base64.decodeBase64() } }.build()
        setConfig(Config.Builder().apply { security = after }.build())
    }

    private suspend fun AdminBatchScope.changeDevice(change: DeviceConfig.Builder.() -> Unit) {
        val before = getConfig(ConfigType.DEVICE_CONFIG).device ?: DeviceConfig.Builder().build()
        setConfig(Config.Builder().apply { device = before.newBuilder().apply(change).build() }.build())
    }

    private suspend fun AdminBatchScope.changeBluetooth(access: BluetoothAccess) {
        val before = getConfig(ConfigType.BLUETOOTH_CONFIG).bluetooth ?: BluetoothConfig.Builder().build()
        setConfig(Config.Builder().apply { bluetooth = before.with(access) }.build())
    }

    private suspend fun AdminBatchScope.changePosition(changes: NodeConfiguration) {
        val isAny = with(changes) { listOf(positionBroadcastSec, gpsUpdateSec, smartBroadcast, positionFlags) }
        if (isAny.all { it == null }) return
        val after = (getConfig(ConfigType.POSITION_CONFIG).position ?: PositionConfig.Builder().build()).newBuilder()
        changes.positionBroadcastSec?.let { after.position_broadcast_secs = it }
        changes.gpsUpdateSec?.let { after.gps_update_interval = it }
        changes.smartBroadcast?.let { after.position_broadcast_smart_enabled = it }
        changes.positionFlags?.let { flags -> after.position_flags = flags.sumOf { it.bit } }
        setConfig(Config.Builder().apply { position = after.build() }.build())
    }

    private suspend fun AdminBatchScope.changeTelemetry(change: TelemetryConfig.Builder.() -> Unit) {
        val before = getModuleConfig(ModuleConfigType.TELEMETRY_CONFIG).telemetry ?: TelemetryConfig.Builder().build()
        setModuleConfig(ModuleConfig.Builder().apply { telemetry = before.newBuilder().apply(change).build() }.build())
    }

    /** Without the bell, the rest of the notifications of the node stay as they were. */
    private suspend fun AdminBatchScope.changeBell(isOn: Boolean) {
        val before = getModuleConfig(ModuleConfigType.EXTNOTIF_CONFIG).external_notification
        val after = (before ?: ExternalNotificationConfig.Builder().build()).newBuilder()
        if (isOn) after.enabled = true
        after.alert_bell_buzzer = isOn
        setModuleConfig(ModuleConfig.Builder().apply { external_notification = after.build() }.build())
    }

    private suspend fun <T> answer(ask: suspend () -> T): AppResult<T> =
        try {
            AppResult.Ok(ask())
        } catch (e: AdminResultException) {
            AppResult.Err(e.appError)
        }
}

/** Why a node did not do what an administrator asked. */
internal val AdminResultException.appError: AppError
    get() =
        when (this) {
            is AdminResultException.Timeout -> AppError.Timeout("node configuration")
            is AdminResultException.NodeUnreachable -> AppError.NotConnected
            is AdminResultException.SessionKeyExpired, is AdminResultException.Unauthorized -> AppError.NotAuthorized
            is AdminResultException.RateLimited -> AppError.Refused("RATE_LIMITED")
            is AdminResultException.RoutingFailed -> error.appError
        }

private val Routing.Error.appError: AppError
    get() =
        when (this) {
            // The gateway repeated the packet and heard nothing.
            Routing.Error.MAX_RETRANSMIT -> AppError.Timeout("node configuration")

            Routing.Error.NOT_AUTHORIZED, Routing.Error.ADMIN_PUBLIC_KEY_UNAUTHORIZED -> AppError.NotAuthorized

            else -> AppError.Refused(name)
        }

/** The same, for a packet that the app sent by itself. */
internal val SendFailure.appError: AppError
    get() =
        when (this) {
            SendFailure.Timeout, SendFailure.MaxRetransmit, SendFailure.AckTimeout -> {
                AppError.Timeout("node configuration")
            }

            SendFailure.Disconnected -> {
                AppError.NotConnected
            }

            is SendFailure.Other -> {
                routingError.appError
            }

            // The gateway did not even send it, for example because it does not have the key of that node yet.
            is SendFailure.QueueRejected if Routing.Error.fromValue(res) != null -> {
                checkNotNull(Routing.Error.fromValue(res)).appError
            }

            else -> {
                AppError.Refused(this::class.simpleName.orEmpty())
            }
        }

/** The firmware has no sign, and says "never" with its largest number, which would be negative here. */
internal val Int.unsigned: Int
    get() = if (this < 0) Int.MAX_VALUE else this

internal val PositionConfig.intervals: TrackerIntervals
    get() = TrackerIntervals(positionSec = position_broadcast_secs.unsigned, gpsSec = gps_update_interval.unsigned)

internal val SecurityConfig.administrators: Set<PublicKey>
    get() = admin_key.filter { it.size > 0 }.map { PublicKey(it.base64()) }.toSet()

private fun nodeRoleOrNull(name: String): NodeRole? = NodeRole.entries.find { it.name == name }

private val PositionFlag.bit: Int
    get() = PositionConfig.PositionFlags.valueOf(name).value

private fun flagsOf(bits: Int): Set<PositionFlag> = PositionFlag.entries.filter { bits and it.bit != 0 }.toSet()
