package org.pawtrace.feature.provisioning

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.format.intervalText
import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.NodeValue
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.RadioPreset
import kotlin.time.Duration.Companion.seconds

@get:StringRes
internal val NodeTemplate.title: Int
    get() =
        when (this) {
            NodeTemplate.TRACKER -> R.string.template_tracker
            NodeTemplate.GATEWAY -> R.string.template_gateway
            NodeTemplate.REPEATER -> R.string.template_repeater
        }

@get:StringRes
internal val NodeTemplate.help: Int
    get() =
        when (this) {
            NodeTemplate.TRACKER -> R.string.template_tracker_help
            NodeTemplate.GATEWAY -> R.string.template_gateway_help
            NodeTemplate.REPEATER -> R.string.template_repeater_help
        }

@get:StringRes
internal val NodeField.title: Int
    get() =
        when (this) {
            NodeField.REGION -> R.string.field_region
            NodeField.RADIO_PRESET -> R.string.field_preset
            NodeField.FREQUENCY_SLOT -> R.string.field_frequency
            NodeField.MAIN_CHANNEL -> R.string.field_main_channel
            NodeField.POSITION_IN_OTHER_CHANNELS -> R.string.field_other_channels
            NodeField.NAME -> R.string.field_name
            NodeField.ADMINISTRATORS -> R.string.field_administrators
            NodeField.ROLE -> R.string.field_role
            NodeField.POSITION_BROADCAST -> R.string.field_position
            NodeField.GPS_UPDATE -> R.string.field_gps
            NodeField.SMART_BROADCAST -> R.string.field_smart
            NodeField.POSITION_FLAGS -> R.string.field_flags
            NodeField.DEVICE_TELEMETRY -> R.string.field_telemetry
            NodeField.EXTERNAL_NOTIFICATION_BELL -> R.string.field_bell
        }

/** Those that come from the group, or that are only of one node, are not in the templates, where the user needs it. */
@get:StringRes
internal val NodeField.help: Int?
    get() =
        when (this) {
            NodeField.ROLE -> R.string.field_role_help
            NodeField.POSITION_BROADCAST -> R.string.field_position_help
            NodeField.GPS_UPDATE -> R.string.field_gps_help
            NodeField.SMART_BROADCAST -> R.string.field_smart_help
            NodeField.POSITION_FLAGS -> R.string.field_flags_help
            NodeField.DEVICE_TELEMETRY -> R.string.field_telemetry_help
            NodeField.EXTERNAL_NOTIFICATION_BELL -> R.string.field_bell_help
            else -> null
        }

/** The names of Meshtastic, the same in every language, so that the user finds them in its documentation. */
@get:StringRes
internal val NodeRole.title: Int
    get() =
        when (this) {
            NodeRole.CLIENT -> R.string.role_client
            NodeRole.CLIENT_MUTE -> R.string.role_client_mute
            NodeRole.CLIENT_HIDDEN -> R.string.role_client_hidden
            NodeRole.CLIENT_BASE -> R.string.role_client_base
            NodeRole.TRACKER -> R.string.role_tracker
            NodeRole.SENSOR -> R.string.role_sensor
            NodeRole.TAK -> R.string.role_tak
            NodeRole.TAK_TRACKER -> R.string.role_tak_tracker
            NodeRole.ROUTER -> R.string.role_router
            NodeRole.ROUTER_LATE -> R.string.role_router_late
        }

@get:StringRes
internal val NodeRole.help: Int
    get() =
        when (this) {
            NodeRole.CLIENT -> R.string.role_client_help
            NodeRole.CLIENT_MUTE -> R.string.role_client_mute_help
            NodeRole.CLIENT_HIDDEN -> R.string.role_client_hidden_help
            NodeRole.CLIENT_BASE -> R.string.role_client_base_help
            NodeRole.TRACKER -> R.string.role_tracker_help
            NodeRole.SENSOR -> R.string.role_sensor_help
            NodeRole.TAK -> R.string.role_tak_help
            NodeRole.TAK_TRACKER -> R.string.role_tak_tracker_help
            NodeRole.ROUTER -> R.string.role_router_help
            NodeRole.ROUTER_LATE -> R.string.role_router_late_help
        }

@get:StringRes
internal val PositionFlag.title: Int
    get() =
        when (this) {
            PositionFlag.ALTITUDE -> R.string.flag_altitude
            PositionFlag.ALTITUDE_MSL -> R.string.flag_altitude_msl
            PositionFlag.GEOIDAL_SEPARATION -> R.string.flag_geoid
            PositionFlag.DOP -> R.string.flag_dop
            PositionFlag.HVDOP -> R.string.flag_hvdop
            PositionFlag.SATINVIEW -> R.string.flag_satellites
            PositionFlag.SEQ_NO -> R.string.flag_sequence
            PositionFlag.TIMESTAMP -> R.string.flag_time
            PositionFlag.HEADING -> R.string.flag_heading
            PositionFlag.SPEED -> R.string.flag_speed
        }

@Composable
internal fun text(value: NodeValue): String =
    when (value) {
        is NodeValue.Role -> stringResource(value.role.title)
        is NodeValue.Interval -> everyText(value)
        is NodeValue.Switch -> stringResource(if (value.isOn) R.string.value_yes else R.string.value_no)
        is NodeValue.Region -> value.name
        is NodeValue.Preset -> value.preset.title
        is NodeValue.Slot -> stringResource(value.slot.title)
        is NodeValue.Channel -> channelText(value.channel)
        is NodeValue.Name -> value.name.long
        is NodeValue.Administrators -> administratorsText(value)
        is NodeValue.Flags -> flagsText(value.flags)
    }

/** As Meshtastic writes it, for example `LongFast`. */
private val RadioPreset.title: String
    get() = name.split('_').joinToString("") { it.lowercase().replaceFirstChar(Char::uppercase) }

private val FrequencySlot.title: Int
    get() =
        when (this) {
            FrequencySlot.PUBLIC_MESH -> R.string.value_frequency_public
            FrequencySlot.BY_CHANNEL_NAME -> R.string.value_frequency_own
            FrequencySlot.OTHER -> R.string.value_frequency_other
        }

@Composable
private fun administratorsText(value: NodeValue.Administrators): String {
    val count = value.keys.size
    if (count == 0) return stringResource(R.string.value_nobody)
    return pluralStringResource(R.plurals.value_nodes, count, count)
}

/** Never its key, but whether anyone can have it. */
@Composable
private fun channelText(channel: NodeChannel): String {
    val name =
        stringResource(
            if (channel.isPublic) R.string.value_channel_public else R.string.value_channel_private,
            channel.name,
        )
    return when (channel.positionPrecisionBits) {
        0 -> stringResource(R.string.value_channel_no_place, name)
        in 1..<Int.SIZE_BITS -> stringResource(R.string.value_channel_rough_place, name)
        else -> name
    }
}

@Composable
private fun everyText(value: NodeValue.Interval): String =
    when {
        value.isNever -> stringResource(R.string.value_never)
        value.seconds == 0 -> stringResource(R.string.value_firmware)
        else -> stringResource(R.string.value_every, intervalText(value.seconds.seconds))
    }

@Composable
private fun flagsText(flags: Set<PositionFlag>): String {
    val names = PositionFlag.entries.filter { it in flags }.map { stringResource(it.title) }
    return if (names.isEmpty()) stringResource(R.string.value_no_flags) else names.joinToString()
}
