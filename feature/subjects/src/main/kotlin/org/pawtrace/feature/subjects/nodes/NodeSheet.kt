package org.pawtrace.feature.subjects.nodes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.Node
import org.pawtrace.feature.subjects.R
import org.pawtrace.feature.subjects.edit.SectionTitle
import kotlin.time.Duration.Companion.seconds

/** What the app knows about a node and its model (RF-NOD-04). */
@Composable
internal fun NodeSheet(
    item: NodeItem,
    hardware: HardwareCapabilities,
) = Column {
    val node = item.known.node
    Fact(R.string.node_last_heard, item.heardAgo?.let { ageText(it) } ?: stringResource(R.string.node_unheard))
    Fact(
        R.string.node_last_position,
        item.positionAge?.let { ageText(it) } ?: stringResource(R.string.node_no_position),
    )
    Title(R.string.sheet)
    Fact(R.string.sheet_id, node.num.userId)
    Fact(R.string.sheet_model, hardware.productName ?: node.hwModel)
    Fact(R.string.sheet_firmware, node.firmware ?: stringResource(R.string.sheet_firmware_unknown))
    Fact(R.string.sheet_role, node.role)
    Fact(
        R.string.sheet_channel,
        item.known.position
            ?.channel
            ?.let { channelText(it) },
    )
    Fact(R.string.sheet_signal, signalText(node))
    Fact(R.string.sheet_path, node.hopsAway?.let { pathText(it) })
    Fact(R.string.sheet_key, node.publicKey?.base64)
    Title(R.string.sheet_abilities)
    Abilities(hardware)
}

@Composable
private fun Abilities(hardware: HardwareCapabilities) {
    if (hardware.hwModel == null) {
        Text(stringResource(R.string.sheet_model_unknown), Modifier.padding(Spacing.Medium))
        return
    }
    val buzzer = if (hardware.hasBuzzer) R.string.sheet_buzzer_yes else R.string.sheet_buzzer_no
    Fact(R.string.sheet_buzzer, stringResource(buzzer))
    val listens = if (hardware.listensBetweenBroadcasts) R.string.sheet_orders_soon else R.string.sheet_orders_late
    Fact(R.string.sheet_orders, stringResource(listens))
    hardware.minPositionReplySec?.let {
        Fact(R.string.sheet_requests, stringResource(R.string.sheet_requests_limit, durationText(it.seconds)))
    }
    hardware.battery?.let {
        Fact(R.string.sheet_battery, stringResource(R.string.sheet_battery_capacity, it.capacityMah))
    }
    if (!hardware.verified) {
        Text(stringResource(R.string.sheet_unverified), Modifier.padding(Spacing.Medium))
    }
}

/** The index only means something to the node of the user, whose first channel is the main one. */
@Composable
private fun channelText(channel: ChannelRef): String =
    if (channel.index == 0) {
        stringResource(R.string.sheet_channel_main)
    } else {
        stringResource(R.string.sheet_channel_other, channel.index)
    }

@Composable
private fun signalText(node: Node): String? =
    listOfNotNull(
        node.lastSnr?.let { stringResource(R.string.node_signal, it) },
        node.lastRssi?.let { stringResource(R.string.sheet_rssi, it) },
    ).joinToString(" · ").ifEmpty { null }

@Composable
private fun pathText(hops: Int): String =
    if (hops == 0) {
        stringResource(R.string.sheet_path_direct)
    } else {
        pluralStringResource(R.plurals.sheet_path_hops, hops, hops)
    }

@Composable
private fun Title(
    @StringRes text: Int,
) = Column(Modifier.padding(start = Spacing.Medium, top = Spacing.Large, end = Spacing.Medium)) { SectionTitle(text) }

/** @param value `null` if no packet has said it yet. */
@Composable
private fun Fact(
    @StringRes name: Int,
    value: String?,
) = ListItem(
    supportingContent = { Text(value ?: stringResource(R.string.sheet_unknown)) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(stringResource(name)) }
