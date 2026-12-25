package org.pawtrace.feature.outings.edit

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

sealed interface EditOutingUiState {
    data object Loading : EditOutingUiState

    @Immutable
    data class Content(
        val outing: Outing,
        val animals: List<Subject>,
        val draft: OutingDraft,
        /** The end of the outing, or now if it goes on. */
        val end: Instant,
        val error: AppError? = null,
    ) : EditOutingUiState {
        /** How many minutes the user can leave out. */
        val minutes: IntRange get() = 0..(end - outing.startedAt).inWholeMinutes.toInt()

        val name: String get() = draft.name ?: outing.name
        val notes: String get() = draft.notes ?: outing.notes
        val early: String get() = draft.early ?: outing.cut.from.minutesOr0 { it - outing.startedAt }
        val late: String get() = draft.late ?: outing.cut.until.minutesOr0 { end - it }
        val isEarlyWrong: Boolean get() = early.toIntOrNull() !in minutes
        val isLateWrong: Boolean get() = late.toIntOrNull() !in minutes
        val leftOut: Set<SubjectId>
            get() = draft.leftOut?.map(::SubjectId)?.toSet() ?: outing.cut.subjects

        /** `null` if what the user wrote is not valid, or if nothing is left. */
        val cut: OutingCut?
            get() {
                if (isEarlyWrong || isLateWrong) return null
                // What the user did not touch stays as it is, also its seconds.
                val from = if (draft.early == null) outing.cut.from else moment(early) { outing.startedAt + it }
                val until = if (draft.late == null) outing.cut.until else moment(late) { end - it }
                val isEmpty = (from ?: outing.startedAt) >= (until ?: end)
                return if (isEmpty) null else OutingCut(from, until, leftOut)
            }

        private fun moment(
            minutes: String,
            at: (Duration) -> Instant,
        ): Instant? = minutes.toInt().takeIf { it > 0 }?.let { at(it.minutes) }
    }
}

private fun Instant?.minutesOr0(count: (Instant) -> Duration): String =
    (this?.let(count)?.inWholeMinutes ?: 0).toString()

/** What the user has changed. What is `null` stays as it was. */
@Serializable
data class OutingDraft(
    val name: String? = null,
    val notes: String? = null,
    val early: String? = null,
    val late: String? = null,
    val leftOut: Set<String>? = null,
)

sealed interface EditOutingUiEvent {
    data class Changed(
        val change: (OutingDraft) -> OutingDraft,
    ) : EditOutingUiEvent

    data class AnimalChecked(
        val id: SubjectId,
        val counts: Boolean,
    ) : EditOutingUiEvent

    data class SaveClicked(
        /** If the user left no name. */
        val usualName: String,
    ) : EditOutingUiEvent
}

sealed interface EditOutingUiEffect {
    /** It is stored, or the outing does not exist any more. */
    data object Close : EditOutingUiEffect
}
