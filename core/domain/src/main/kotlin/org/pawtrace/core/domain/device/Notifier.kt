package org.pawtrace.core.domain.device

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule

/** System notifications of the alerts. The adapter writes the text in the language of the user. */
public interface Notifier {
    /**
     * Shows the alert, or updates it if it is already on screen. Fails with
     * [AppError.NotificationsBlocked] if the user does not allow notifications.
     */
    public suspend fun show(notification: AlertNotification): AppResult<Unit>

    /** Does nothing if the alert is not on screen. */
    public suspend fun cancel(id: AlertEventId)
}

public data class AlertNotification(
    public val event: AlertEvent,
    /** What triggered the alert. It decides the text. */
    public val rule: AlertRule,
    /** `null` for alerts about the gateway. */
    public val subjectName: String? = null,
)
