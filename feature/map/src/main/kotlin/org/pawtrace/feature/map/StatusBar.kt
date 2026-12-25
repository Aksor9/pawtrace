package org.pawtrace.feature.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.component.ConnectionChip
import org.pawtrace.core.designsystem.component.StatusChip
import org.pawtrace.core.designsystem.component.StatusTone
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.tracking.GatewayStatus
import org.pawtrace.core.domain.tracking.UserPlaceSource
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.minutes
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
        state.searchLeft?.let {
            StatusChip(
                stringResource(R.string.search_chip, durationText(it.coerceAtLeast(1.minutes))),
                painterResource(DesignR.drawable.ic_search_mode),
                StatusTone.WARNING,
                onClick = actions.onOpenList,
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
        val startsSearch: (() -> Unit)? =
            { actions.onEvent(MapUiEvent.SearchRequested(SearchRequest.Start())) }.takeIf { state.canSearch }
        val stopsSearch: (() -> Unit)? =
            { actions.onEvent(MapUiEvent.SearchRequested(SearchRequest.Stop())) }.takeIf { state.searchLeft != null }
        if (startsSearch != null || stopsSearch != null) SearchMenu(startsSearch, stopsSearch)
    }
}

/** What is for all the animals at once. What is not possible now is `null`. */
@Composable
private fun SearchMenu(
    onStart: (() -> Unit)?,
    onStop: (() -> Unit)?,
) = Box {
    var isOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = { isOpen = true },
        shape = CircleShape,
        color = colors.surface,
        border = BorderStroke(PawTraceTheme.borders.normal, colors.outlineVariant),
    ) {
        Icon(
            painterResource(DesignR.drawable.ic_more),
            stringResource(R.string.menu),
            Modifier.size(TouchTarget.Minimum).padding(12.dp),
        )
    }
    DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
        listOf(R.string.search_all to onStart, R.string.search_all_stop to onStop).forEach { (text, action) ->
            if (action != null) {
                DropdownMenuItem(
                    { Text(stringResource(text)) },
                    onClick = {
                        isOpen = false
                        action()
                    },
                    Modifier.heightIn(min = TouchTarget.Critical),
                )
            }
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
