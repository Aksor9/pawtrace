package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.device.AlertNotification
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.model.AlertEventId

/** Remembers what is on screen. */
public class FakeNotifier : Notifier {
    private val onScreen = LinkedHashMap<AlertEventId, AlertNotification>()

    /** Whether the user allows notifications. */
    public var allowed: Boolean = true

    public val shown: List<AlertNotification> get() = onScreen.values.toList()

    override suspend fun show(notification: AlertNotification): AppResult<Unit> {
        if (!allowed) return AppResult.Err(AppError.NotificationsBlocked)
        onScreen[notification.event.id] = notification
        return DONE
    }

    override suspend fun cancel(id: AlertEventId) {
        onScreen.remove(id)
    }
}
