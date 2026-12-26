package org.pawtrace.core.designsystem.format

import androidx.annotation.StringRes
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.RadioPreset

// What the app writes in a node.

@get:StringRes
val NodeField.title: Int
    get() =
        when (this) {
            NodeField.REGION -> R.string.field_region
            NodeField.RADIO_PRESET -> R.string.field_preset
            NodeField.FREQUENCY_SLOT -> R.string.field_frequency
            NodeField.MAIN_CHANNEL -> R.string.field_main_channel
            NodeField.POSITION_IN_OTHER_CHANNELS -> R.string.field_other_channels
            NodeField.NAME -> R.string.field_name
            NodeField.ADMINISTRATORS -> R.string.field_administrators
            NodeField.BLUETOOTH -> R.string.field_bluetooth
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
val NodeField.help: Int?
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

@get:StringRes
val BluetoothState.title: Int
    get() =
        when (this) {
            BluetoothState.OFF -> R.string.bluetooth_off
            BluetoothState.NO_PIN -> R.string.bluetooth_no_pin
            BluetoothState.FACTORY_PIN -> R.string.bluetooth_factory_pin
            BluetoothState.OWN_PIN -> R.string.bluetooth_own_pin
            BluetoothState.SCREEN_PIN -> R.string.bluetooth_screen_pin
        }

/** The names of Meshtastic, the same in every language, so that the user finds them in its documentation. */
@get:StringRes
val NodeRole.title: Int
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
val NodeRole.help: Int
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
val PositionFlag.title: Int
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

/** As Meshtastic writes it, for example `LongFast`. */
val RadioPreset.title: String
    get() = name.split('_').joinToString("") { it.lowercase().replaceFirstChar(Char::uppercase) }
