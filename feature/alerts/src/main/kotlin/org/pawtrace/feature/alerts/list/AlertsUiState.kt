package org.pawtrace.feature.alerts.list

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.alert.RuleAudience
import org.pawtrace.core.domain.alert.RuleType
import org.pawtrace.core.domain.device.NotificationAccess
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import kotlin.time.Instant

@Immutable
data class AlertsUiState(
    val isLoading: Boolean = true,
    /** To say the day of the alerts that are not from today. */
    val now: Instant = Instant.DISTANT_PAST,
    /** Those that go on, newest first. */
    val active: List<ActiveAlert> = emptyList(),
    val rules: List<RuleItem> = emptyList(),
    val settings: AppSettings = AppSettings.DEFAULT,
    val access: NotificationAccess = NotificationAccess(),
    val error: AppError? = null,
)

data class ActiveAlert(
    val event: AlertEvent,
    /** `null` for those about the gateway. */
    val subjectName: String? = null,
)

data class RuleItem(
    val rule: AlertRule,
    val type: RuleType,
    val audience: RuleAudience = RuleAudience.EVERYONE,
    /** Who it is for, unless it is for everyone. */
    val names: List<String> = emptyList(),
    /** The name of its zone, or that of the marker from which it measures. */
    val place: String? = null,
    /** The number that decides, which can be that of the settings. */
    val limit: Int? = null,
)

sealed interface AlertsUiEvent {
    /** What the user asks to store. */
    sealed interface Change : AlertsUiEvent

    data class Acknowledged(
        val id: AlertEventId,
    ) : Change

    /** It has to say it again later. */
    data class Snoozed(
        val id: AlertEventId,
    ) : Change

    data class RuleSwitched(
        val rule: AlertRule,
        val isOn: Boolean,
    ) : Change

    data class LockScreenSwitched(
        val isOn: Boolean,
    ) : Change

    /** The user comes back, maybe from the settings of the phone. */
    data object Returned : AlertsUiEvent

    /** The change that failed, once more. */
    data object Retried : AlertsUiEvent
}
