package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.device.AlertNotification
import org.pawtrace.core.domain.device.NotificationAccess
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.device.OutOfSyncNotification
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Severity

/** Remembers what is on screen. */
public class FakeNotifier : Notifier {
    private val onScreen = LinkedHashMap<AlertEventId, AlertNotification>()

    /** Whether the user allows notifications. */
    public var allowed: Boolean = true

    public var canCoverLockScreen: Boolean = true

    public val shown: List<AlertNotification> get() = onScreen.values.toList()

    override suspend fun show(notification: AlertNotification): AppResult<Unit> {
        if (!allowed) return AppResult.Err(AppError.NotificationsBlocked)
        onScreen[notification.event.id] = notification
        return DONE
    }

    /** The collars that did not go back to normal. */
    public val outOfSync: List<OutOfSyncNotification> get() = desynced.values.toList()

    private val desynced = LinkedHashMap<NodeNum, OutOfSyncNotification>()

    override suspend fun showOutOfSync(notification: OutOfSyncNotification): AppResult<Unit> {
        if (!allowed) return AppResult.Err(AppError.NotificationsBlocked)
        desynced[notification.collar] = notification
        return DONE
    }

    override suspend fun cancelOutOfSync(collar: NodeNum) {
        desynced.remove(collar)
    }

    override fun access(): NotificationAccess =
        NotificationAccess(if (allowed) emptySet() else Severity.entries.toSet(), canCoverLockScreen)

    override suspend fun cancel(id: AlertEventId) {
        onScreen.remove(id)
    }
}
