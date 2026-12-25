package org.pawtrace.feature.provisioning

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.format.intervalText
import org.pawtrace.core.designsystem.format.title
import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.NodeValue
import org.pawtrace.core.model.PositionFlag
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
        is NodeValue.Bluetooth -> stringResource(value.state.title)
        is NodeValue.Flags -> flagsText(value.flags)
    }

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
