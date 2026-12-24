package org.pawtrace.core.domain.device

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.Severity

/** System notifications of the alerts. The adapter writes the text in the language of the user. */
public interface Notifier {
    /**
     * Shows the alert, or updates it if it is already on screen. Fails with
     * [AppError.NotificationsBlocked] if the user does not allow notifications.
     */
    public suspend fun show(notification: AlertNotification): AppResult<Unit>

    /** What the phone allows now. The user changes it outside the app, so read it again when they come back. */
    public fun access(): NotificationAccess

    /** Does nothing if the alert is not on screen. */
    public suspend fun cancel(id: AlertEventId)
}

/** What the user allows to the alerts in the settings of the phone. */
public data class NotificationAccess(
    /** Those that are not shown at all. */
    public val blocked: Set<Severity> = emptySet(),
    public val canCoverLockScreen: Boolean = true,
)

public data class AlertNotification(
    public val event: AlertEvent,
    /** `null` for alerts about the gateway. */
    public val subjectName: String? = null,
)
