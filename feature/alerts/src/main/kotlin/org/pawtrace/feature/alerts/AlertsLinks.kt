package org.pawtrace.feature.alerts

import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId

/** Where the list of alerts leads, in the app and in the phone. */
class AlertsLinks(
    val onBack: () -> Unit,
    /** `null` for a new one. */
    val onOpenRule: (RuleId?) -> Unit,
    val onOpenLog: () -> Unit,
    val onShowOnMap: (SubjectId) -> Unit,
    val phone: PhoneSettings,
)

/** What only the settings of the phone can change. */
interface PhoneSettings {
    fun allowNotifications()

    /** The sound, the vibration and whether it is heard in Do Not Disturb. */
    fun changeSound(severity: Severity)

    fun allowLockScreen()
}
