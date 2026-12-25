package org.pawtrace.feature.outings.start

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.outing.CheckLight
import org.pawtrace.core.domain.outing.Checklist
import org.pawtrace.core.domain.search.FasterCost
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

@Immutable
data class NewOutingUiState(
    /** `null` until everything has been looked at. */
    val checklist: Checklist? = null,
    /** Those that go out. */
    val goers: Set<SubjectId> = emptySet(),
    /** Without one, the outing is called as its day. */
    val name: String = "",
    val today: Instant = Instant.DISTANT_PAST,
    /** How many minutes before the start are part of the outing, as the user writes them. */
    val previous: String = "",
    val error: AppError? = null,
    /** What the user decides now. */
    val question: OutingModeQuestion? = null,
) {
    /** `null` if what the user wrote is not valid. */
    val previousMin: Int? get() = previous.toIntOrNull()?.takeIf { it in Defaults.OUTING_INCLUDE_PREVIOUS_MIN.range }

    val light: CheckLight? get() = checklist?.lightFor(goers)

    /** A red light does not stop anyone (UJ-04). */
    val canStart: Boolean get() = checklist != null && goers.isNotEmpty() && previousMin != null
}

/** Whether the collar of an animal is faster during its outings, once the user knows what it costs. */
@Immutable
data class OutingModeQuestion(
    val animal: SubjectId,
    val cost: FasterCost,
)

sealed interface NewOutingUiEvent {
    data class AnimalChecked(
        val id: SubjectId,
        val goes: Boolean,
    ) : NewOutingUiEvent

    /** Before turning it on, the app says what it costs. */
    data class OutingModeSwitched(
        val id: SubjectId,
        val isOn: Boolean,
    ) : NewOutingUiEvent

    data class OutingModeAnswered(
        val isYes: Boolean,
    ) : NewOutingUiEvent

    data class NameChanged(
        val name: String,
    ) : NewOutingUiEvent

    data class PreviousChanged(
        val text: String,
    ) : NewOutingUiEvent

    /** The user comes back, maybe from the settings of the phone. */
    data object Returned : NewOutingUiEvent

    /** What failed, once more. */
    data object Retried : NewOutingUiEvent

    data class StartClicked(
        /** If the user wrote no name. */
        val usualName: String,
    ) : NewOutingUiEvent
}

sealed interface NewOutingUiEffect {
    data object Started : NewOutingUiEffect
}
