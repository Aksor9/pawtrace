package org.pawtrace.feature.provisioning.template

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Setting
import org.pawtrace.core.domain.settings.TemplateField

data class EditTemplateUiState(
    val template: NodeTemplate,
    /** `null` until they are read. The values of the template are here. */
    val settings: AppSettings? = null,
    /** The last change could not be saved. */
    val error: AppError? = null,
) {
    fun writes(field: TemplateField): Boolean = settings != null && field in settings[template.written]

    /** There is something to go back from. */
    val isChanged: Boolean get() = settings != null && template.settings.any(settings::isChanged)

    /** The GPS is slower than the radio, so the node would say the same place more than once. */
    val repeatsPositions: Boolean
        get() =
            settings != null &&
                writes(TemplateField.POSITION_BROADCAST) &&
                writes(TemplateField.GPS_UPDATE) &&
                settings[template.gpsUpdate] > settings[template.positionBroadcast]
}

/** Every change is saved at once. */
sealed interface EditTemplateUiEvent {
    data class FieldSwitched(
        val field: TemplateField,
        val isWritten: Boolean,
    ) : EditTemplateUiEvent

    data class ValueChanged<T : Any>(
        val setting: Setting<T>,
        val value: T,
    ) : EditTemplateUiEvent

    data object ResetConfirmed : EditTemplateUiEvent

    data object ErrorDismissed : EditTemplateUiEvent
}
