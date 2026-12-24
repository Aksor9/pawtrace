package org.pawtrace.feature.alerts.rule

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.alert.DefaultAlertRules
import org.pawtrace.core.domain.alert.RuleAudience
import org.pawtrace.core.domain.alert.RuleDraft
import org.pawtrace.core.domain.alert.RuleProblem
import org.pawtrace.core.domain.alert.RuleType
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.UserMarker

/** The form of a rule. */
sealed interface EditRuleUiState {
    data object Loading : EditRuleUiState

    @Immutable
    data class Form(
        val draft: RuleDraft,
        /** `null` for a new one. */
        val id: RuleId?,
        /** There is something that would be lost by leaving. */
        val isChanged: Boolean = false,
        /** What the limits are worth if the rule has none. */
        val settings: AppSettings = AppSettings.DEFAULT,
        /** Without the archived ones, unless the rule is for them. */
        val subjects: List<Subject> = emptyList(),
        val groups: List<SubjectGroup> = emptyList(),
        val zones: List<Geofence> = emptyList(),
        val markers: List<UserMarker> = emptyList(),
        /** What is wrong, once the user has tried to save. */
        val problems: Set<RuleProblem> = emptySet(),
        val error: AppError? = null,
    ) : EditRuleUiState {
        val isNew: Boolean get() = id == null

        /** Those that the app comes with can only be turned off. */
        val canDelete: Boolean get() = id != null && !DefaultAlertRules.contains(id)
    }
}

sealed interface EditRuleUiEvent {
    /** Something that the user writes or chooses. */
    sealed interface Change : EditRuleUiEvent

    data class TypeChosen(
        val type: RuleType,
    ) : Change

    /** `null` follows the settings. */
    data class LimitChanged(
        val value: Int?,
    ) : Change

    /** Only for the speed. `null` follows the settings. */
    data class DurationChanged(
        val seconds: Int?,
    ) : Change

    data class SeverityChosen(
        val severity: Severity,
    ) : Change

    data class OutingOnlyChanged(
        val isOn: Boolean,
    ) : Change

    data class AudienceChosen(
        val audience: RuleAudience,
    ) : Change

    data class GroupChecked(
        val id: GroupId,
        val isIn: Boolean,
    ) : Change

    data class SubjectChecked(
        val id: SubjectId,
        val isIn: Boolean,
    ) : Change

    data class ZoneChosen(
        val id: GeofenceId,
    ) : Change

    data class TriggerChosen(
        val trigger: GeofenceTrigger,
    ) : Change

    /** From where the leash measures. `null` is the user. */
    data class MarkerChosen(
        val id: MarkerId?,
    ) : Change

    /** From where it measures while nobody knows where the user is. `null` is nowhere. */
    data class FallbackChosen(
        val id: MarkerId?,
    ) : Change

    data object SaveClicked : EditRuleUiEvent

    data object DeleteConfirmed : EditRuleUiEvent

    /** What failed, once more. */
    data object Retried : EditRuleUiEvent
}

sealed interface EditRuleUiEffect {
    /** There is nothing else to do here. */
    data object Close : EditRuleUiEffect
}

internal fun RuleDraft.after(change: EditRuleUiEvent.Change): RuleDraft =
    when (change) {
        is EditRuleUiEvent.TypeChosen -> {
            // The numbers of a type mean nothing in another one.
            copy(type = change.type, severity = change.type.severity, limit = null, sustainedSec = null)
        }

        is EditRuleUiEvent.LimitChanged -> {
            copy(limit = change.value)
        }

        is EditRuleUiEvent.DurationChanged -> {
            copy(sustainedSec = change.seconds)
        }

        is EditRuleUiEvent.SeverityChosen -> {
            copy(severity = change.severity)
        }

        is EditRuleUiEvent.OutingOnlyChanged -> {
            copy(outingOnly = change.isOn)
        }

        is EditRuleUiEvent.AudienceChosen -> {
            copy(audience = change.audience)
        }

        is EditRuleUiEvent.GroupChecked -> {
            copy(groups = groups.with(change.id.value, change.isIn))
        }

        is EditRuleUiEvent.SubjectChecked -> {
            copy(subjects = subjects.with(change.id.value, change.isIn))
        }

        is EditRuleUiEvent.ZoneChosen -> {
            copy(zone = change.id.value)
        }

        is EditRuleUiEvent.TriggerChosen -> {
            copy(trigger = change.trigger)
        }

        is EditRuleUiEvent.MarkerChosen -> {
            copy(marker = change.id?.value)
        }

        is EditRuleUiEvent.FallbackChosen -> {
            copy(fallback = change.id?.value)
        }
    }

private fun Set<String>.with(
    id: String,
    isIn: Boolean,
) = if (isIn) this + id else this - id
