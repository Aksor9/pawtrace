package org.pawtrace.feature.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ConnectionChip
import org.pawtrace.core.designsystem.component.StatusChip
import org.pawtrace.core.designsystem.component.StatusTone
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.tracking.GatewayStatus
import org.pawtrace.core.domain.tracking.UserPlaceSource
import kotlin.math.roundToInt
import org.pawtrace.core.designsystem.R as DesignR

/** What the user must see at all times (RF-CON-07, RF-CON-11). */
@Composable
internal fun StatusBar(
    state: MapUiState,
    actions: MapActions,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        ConnectionChip(state.gateway.connection, onClick = actions.onConnectionClick)
        GatewayChip(state.gateway)
        state.outingDuration?.let {
            val text = stringResource(R.string.outing_chip, durationText(it))
            StatusChip(
                text,
                painterResource(DesignR.drawable.ic_timer),
                StatusTone.NEUTRAL,
                onClick = actions.onOutingClick,
            )
        }
        state.user?.takeIf { it.source == UserPlaceSource.GATEWAY }?.let { place ->
            StatusChip(
                text = stringResource(R.string.user_from_gateway, ageText(place.age)),
                icon = painterResource(DesignR.drawable.ic_locate),
                tone = StatusTone.NEUTRAL,
                onClick = { actions.onEvent(MapUiEvent.UserSourceClicked) },
            )
        }
        if (state.isLeashInactive) {
            // Touching it asks for what the phone needs to know where the user is.
            StatusChip(
                stringResource(R.string.leash_inactive),
                painterResource(DesignR.drawable.ic_warning),
                StatusTone.CRITICAL,
                onClick = { actions.onEvent(MapUiEvent.CenterOnMeClicked) },
            )
        }
        if (state.canStartOuting) {
            StatusChip(
                stringResource(R.string.outing_start),
                painterResource(DesignR.drawable.ic_route),
                StatusTone.NEUTRAL,
                onClick = actions.onNewOuting,
            )
        }
    }
}

/** Battery of the node and how busy its channel is, if the node says them. */
@Composable
private fun GatewayChip(gateway: GatewayStatus) {
    val battery = gateway.battery
    val parts =
        listOfNotNull(
            battery?.let {
                stringResource(if (it.isLow) R.string.gateway_battery_low else R.string.gateway_battery, it.percent)
            },
            gateway.channelUtilizationPct?.let { stringResource(R.string.gateway_channel, it.roundToInt()) },
        )
    if (parts.isEmpty()) return
    val isLow = battery?.isLow == true
    StatusChip(
        text = parts.joinToString(stringResource(R.string.gateway_separator)),
        icon = painterResource(if (isLow) DesignR.drawable.ic_battery_low else DesignR.drawable.ic_battery),
        tone = if (isLow) StatusTone.CRITICAL else StatusTone.NEUTRAL,
    )
}
