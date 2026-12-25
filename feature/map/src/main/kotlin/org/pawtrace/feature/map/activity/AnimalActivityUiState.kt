package org.pawtrace.feature.map.activity

import androidx.compose.runtime.Immutable
import org.pawtrace.core.domain.activity.ActivityRecord
import org.pawtrace.core.domain.activity.AnimalOuting
import org.pawtrace.core.domain.activity.PeriodKind
import org.pawtrace.core.domain.activity.PeriodTotals
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.Subject
import java.time.LocalDate

sealed interface AnimalActivityUiState {
    data object Loading : AnimalActivityUiState

    @Immutable
    data class Content(
        val subject: Subject,
        val periods: Periods,
        val records: List<ActivityRecord>,
        /** Newest first. */
        val outings: List<AnimalOuting>,
        val units: Units = Units.METRIC,
    ) : AnimalActivityUiState
}

/** What the chart shows. */
@Immutable
data class Periods(
    val kind: PeriodKind,
    /** One after another. The last one goes on, unless they are old ones. */
    val shown: List<PeriodTotals>,
    /** The one whose numbers are on the screen. */
    val chosen: PeriodTotals,
    /** The day after the last one of [shown], and that of [chosen]. */
    val shownEnd: LocalDate,
    val chosenEnd: LocalDate,
    /** The next ones in each direction, although they are not in the chart. `null` if there are no more. */
    val before: LocalDate? = null,
    val after: LocalDate? = null,
)

sealed interface AnimalActivityUiEvent {
    data class KindChosen(
        val kind: PeriodKind,
    ) : AnimalActivityUiEvent

    data class PeriodChosen(
        val start: LocalDate,
    ) : AnimalActivityUiEvent
}
