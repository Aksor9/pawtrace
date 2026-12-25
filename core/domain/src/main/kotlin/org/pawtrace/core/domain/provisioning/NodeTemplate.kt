package org.pawtrace.core.domain.provisioning

import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.ChoiceSetting
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.FlagsSetting
import org.pawtrace.core.domain.settings.IntSetting
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.domain.settings.Setting
import org.pawtrace.core.domain.settings.ToggleSetting
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag

/** What the app writes in each kind of node (RF-PRV-01). Its values are settings, so the user can edit them. */
public enum class NodeTemplate(
    /** Those that it writes. The node keeps the rest as they are. */
    public val written: FlagsSetting<NodeField>,
    public val role: ChoiceSetting<NodeRole>,
    public val positionBroadcast: IntSetting,
    public val gpsUpdate: IntSetting,
    public val smartBroadcast: ToggleSetting? = null,
    public val positionFlags: FlagsSetting<PositionFlag>? = null,
    public val deviceTelemetry: IntSetting? = null,
    public val bell: ToggleSetting? = null,
) {
    /** What an animal wears. */
    TRACKER(
        Defaults.TPL_TRACKER_FIELDS,
        Defaults.TPL_TRACKER_ROLE,
        Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS,
        Defaults.TPL_TRACKER_GPS_UPDATE_INTERVAL_SECS,
        Defaults.TPL_TRACKER_SMART_BROADCAST,
        Defaults.TPL_TRACKER_POSITION_FLAGS,
        Defaults.TPL_TRACKER_DEVICE_TELEMETRY_SECS,
        Defaults.TPL_TRACKER_EXTERNAL_NOTIFICATION_BELL,
    ),

    /** What the user carries, connected to the phone. */
    GATEWAY(
        Defaults.TPL_GATEWAY_FIELDS,
        Defaults.TPL_GATEWAY_ROLE,
        Defaults.TPL_GATEWAY_POSITION_BROADCAST_SECS,
        Defaults.TPL_GATEWAY_GPS_UPDATE_INTERVAL_SECS,
        positionFlags = Defaults.TPL_GATEWAY_POSITION_FLAGS,
    ),

    /** What stays in a high place and repeats what it hears. */
    REPEATER(
        Defaults.TPL_REPEATER_FIELDS,
        Defaults.TPL_REPEATER_ROLE,
        Defaults.TPL_REPEATER_POSITION_BROADCAST_SECS,
        Defaults.TPL_REPEATER_GPS_UPDATE_INTERVAL_SECS,
        deviceTelemetry = Defaults.TPL_REPEATER_DEVICE_TELEMETRY_SECS,
    ),
    ;

    /** Those that it can write, in the order in which the user sees them. */
    public val fields: List<NodeField> get() = written.options

    /** Everything that the user can change in it. */
    public val settings: List<Setting<*>> get() = fields.mapNotNull(::settingOf) + written

    /** Where the value of a field is, or `null` if this template never writes it. */
    public fun settingOf(field: NodeField): Setting<*>? =
        when (field) {
            NodeField.MAIN_CHANNEL, NodeField.POSITION_IN_OTHER_CHANNELS -> null
            NodeField.ROLE -> role
            NodeField.POSITION_BROADCAST -> positionBroadcast
            NodeField.GPS_UPDATE -> gpsUpdate
            NodeField.SMART_BROADCAST -> smartBroadcast
            NodeField.POSITION_FLAGS -> positionFlags
            NodeField.DEVICE_TELEMETRY -> deviceTelemetry
            NodeField.EXTERNAL_NOTIFICATION_BELL -> bell
        }

    /** What it writes with these settings, in a node that can do everything. */
    public fun valuesIn(settings: AppSettings): NodeConfiguration {
        val chosen = settings[written]

        fun <T : Any> valueOf(
            field: NodeField,
            setting: Setting<T>?,
        ): T? = setting?.takeIf { field in chosen }?.let(settings::get)
        return NodeConfiguration(
            role = valueOf(NodeField.ROLE, role),
            positionBroadcastSec = valueOf(NodeField.POSITION_BROADCAST, positionBroadcast),
            gpsUpdateSec = valueOf(NodeField.GPS_UPDATE, gpsUpdate),
            smartBroadcast = valueOf(NodeField.SMART_BROADCAST, smartBroadcast),
            positionFlags = valueOf(NodeField.POSITION_FLAGS, positionFlags),
            deviceTelemetrySec = valueOf(NodeField.DEVICE_TELEMETRY, deviceTelemetry),
            externalNotificationBell = valueOf(NodeField.EXTERNAL_NOTIFICATION_BELL, bell),
        )
    }
}
