package org.pawtrace.feature.outings.start

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.connectionText
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.outing.CheckLight
import org.pawtrace.core.domain.outing.Checklist
import org.pawtrace.core.domain.outing.GatewayCheck
import org.pawtrace.core.domain.outing.LocationCheck
import org.pawtrace.core.domain.outing.MapCoverage
import org.pawtrace.feature.outings.NewOutingLinks
import org.pawtrace.feature.outings.R

/** What does not depend on who goes. */
@Composable
internal fun Needs(
    checklist: Checklist,
    links: NewOutingLinks,
    onSolve: (SuggestedAction) -> Unit,
) {
    CheckItem(
        checklist.gateway.light,
        stringResource(R.string.check_gateway),
        checklist.gateway.text(),
        CheckAction(stringResource(R.string.check_gateway_open), links.onOpenGateways),
    )
    CheckItem(
        checklist.map.light,
        stringResource(R.string.check_map),
        stringResource(checklist.map.coverage.text),
        CheckAction(stringResource(R.string.check_map_open), links.onOpenMaps),
    )
    val location = checklist.location.solution
    CheckItem(
        checklist.location.light,
        stringResource(R.string.check_location),
        stringResource(checklist.location.text),
        CheckAction(stringResource(location.label)) { onSolve(location) },
    )
    val blocked = AppError.NotificationsBlocked
    val isAllowed = checklist.notifications.light == CheckLight.GREEN
    CheckItem(
        checklist.notifications.light,
        stringResource(R.string.check_notifications),
        stringResource(if (isAllowed) R.string.check_notifications_ready else blocked.message),
        CheckAction(stringResource(blocked.suggestedAction.label)) { onSolve(blocked.suggestedAction) },
    )
}

@Composable
private fun GatewayCheck.text(): String {
    val battery = status.battery
    return when {
        status.connection !is ConnectionState.Ready -> {
            stringResource(R.string.check_gateway_missing, connectionText(status.connection))
        }

        battery == null -> {
            stringResource(R.string.check_gateway_ready)
        }

        battery.isLow -> {
            stringResource(R.string.check_gateway_battery_low, battery.percent)
        }

        else -> {
            stringResource(R.string.check_gateway_battery, battery.percent)
        }
    }
}

private val MapCoverage.text: Int
    get() =
        when (this) {
            MapCoverage.HERE -> R.string.check_map_here
            MapCoverage.ELSEWHERE -> R.string.check_map_elsewhere
            MapCoverage.UNKNOWN_PLACE -> R.string.check_map_unknown
            MapCoverage.NONE -> R.string.check_map_none
        }

private val LocationCheck.text: Int
    get() =
        when (light) {
            CheckLight.GREEN -> R.string.check_location_ready
            CheckLight.YELLOW -> R.string.check_location_gateway
            CheckLight.RED -> R.string.check_location_missing
        }

private val LocationCheck.solution: SuggestedAction
    get() =
        if (whereabouts.availability == LocationAvailability.TURNED_OFF) {
            SuggestedAction.TURN_ON_LOCATION
        } else {
            SuggestedAction.ALLOW_LOCATION
        }
