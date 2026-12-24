package org.pawtrace.core.domain.alert

import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Severity
import kotlin.time.Duration.Companion.seconds

/** What the data of now says about the condition of a rule. */
internal sealed interface Reading {
    /** Nobody can tell, so nothing changes. */
    data object Unknown : Reading

    /** False, and beyond the hysteresis. */
    data object Clear : Reading

    /** False, but not enough to say that it is over. */
    data object Between : Reading

    /** True, but only in one position or for a short time. */
    data object Unconfirmed : Reading

    data class Met(
        val severity: Severity,
        val details: AlertDetails,
    ) : Reading
}

/** The connection comes and goes in the mountains, so only a long cut counts (RF-ALR-04). */
internal fun AlertInput.readGateway(rule: AlertRule.GatewayDisconnected): Reading =
    when (link) {
        GatewayLink.Unwanted, is GatewayLink.Listening -> {
            Reading.Clear
        }

        is GatewayLink.Down -> {
            val silence = now - link.since
            val limit = rule.after ?: settings[Defaults.ALERT_GATEWAY_DISCONNECTED_SEC].seconds
            if (silence < limit) {
                Reading.Unconfirmed
            } else {
                Reading.Met(rule.common.severity, AlertDetails.Silence(link.since))
            }
        }
    }
