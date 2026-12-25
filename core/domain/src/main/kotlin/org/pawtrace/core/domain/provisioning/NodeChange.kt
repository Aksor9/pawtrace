package org.pawtrace.core.domain.provisioning

import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.settings.TemplateField
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag

/** The value of a [TemplateField], to show it. */
public sealed interface NodeValue {
    public data class Role(
        public val role: NodeRole,
    ) : NodeValue

    /** How often something happens. */
    public data class Interval(
        /** 0 is the default of the firmware. */
        public val seconds: Int,
    ) : NodeValue {
        public val isNever: Boolean get() = seconds == Int.MAX_VALUE
    }

    public data class Switch(
        public val isOn: Boolean,
    ) : NodeValue

    public data class Flags(
        public val flags: Set<PositionFlag>,
    ) : NodeValue
}

/** Something that will not be as it was in a node (RF-PRV-02). */
public data class NodeChange(
    public val field: TemplateField,
    /** `null` if the node did not say it, or if this version of the app does not know it. */
    public val before: NodeValue?,
    public val after: NodeValue,
)

/** What has to change to have the [wanted] values. Those that are `null` can be anything. */
public fun NodeConfiguration.changesTo(wanted: NodeConfiguration): List<NodeChange> =
    TemplateField.entries.mapNotNull { field ->
        val before = valueOf(field)
        wanted.valueOf(field)?.takeIf { it != before }?.let { NodeChange(field, before, it) }
    }

private fun NodeConfiguration.valueOf(field: TemplateField): NodeValue? =
    when (field) {
        TemplateField.ROLE -> role?.let(NodeValue::Role)
        TemplateField.POSITION_BROADCAST -> positionBroadcastSec?.let(NodeValue::Interval)
        TemplateField.GPS_UPDATE -> gpsUpdateSec?.let(NodeValue::Interval)
        TemplateField.SMART_BROADCAST -> smartBroadcast?.let(NodeValue::Switch)
        TemplateField.POSITION_FLAGS -> positionFlags?.let(NodeValue::Flags)
        TemplateField.DEVICE_TELEMETRY -> deviceTelemetrySec?.let(NodeValue::Interval)
        TemplateField.EXTERNAL_NOTIFICATION_BELL -> externalNotificationBell?.let(NodeValue::Switch)
    }
