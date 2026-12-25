package org.pawtrace.feature.map.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.activity.ActivityCalendar
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.domain.activity.AnimalOuting
import org.pawtrace.core.domain.activity.PeriodKind
import org.pawtrace.core.domain.activity.RouteBook
import org.pawtrace.core.domain.activity.records
import org.pawtrace.core.domain.activity.totalsPer
import org.pawtrace.core.domain.repository.ActivityRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import java.time.LocalDate

/** All that an animal has done in its outings (RF-EST-08, RF-EST-09). */
@HiltViewModel(assistedFactory = AnimalActivityViewModel.Factory::class)
class AnimalActivityViewModel
    @AssistedInject
    constructor(
        @Assisted id: String,
        subjects: SubjectRepository,
        activities: ActivityRepository,
        private val routes: RouteBook,
        settings: SettingsRepository,
        private val clock: Clock,
        private val dispatchers: DispatcherProvider,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(id: String): AnimalActivityViewModel
        }

        private val id = SubjectId(id)
        private val choice = MutableStateFlow(Choice())

        val state: StateFlow<AnimalActivityUiState> =
            combine(
                subjects.subjects,
                activities.ofSubject(this.id),
                settings.settings,
                choice,
            ) { subjects, outings, settings, choice ->
                subjects.find { it.id == this.id }?.let { subject ->
                    val calendar = ActivityCalendar(settings[Defaults.STATS_WEEK_STARTS_ON])
                    val periods = outings.periodsFor(choice, calendar)
                    AnimalActivityUiState.Content(
                        subject,
                        periods,
                        outings.records(),
                        outings,
                        settings[Defaults.UI_UNITS],
                    )
                } ?: AnimalActivityUiState.Loading
            }.flowOn(dispatchers.default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), AnimalActivityUiState.Loading)

        fun onEvent(event: AnimalActivityUiEvent) =
            choice.update {
                when (event) {
                    is AnimalActivityUiEvent.KindChosen -> Choice(event.kind)
                    is AnimalActivityUiEvent.PeriodChosen -> it.copy(start = event.start)
                }
            }

        /** Only of the outings that are on the screen, because each one has thousands of positions. */
        suspend fun routeIn(outing: OutingId): ActivityRoute? =
            withContext(dispatchers.default) {
                routes
                    .routes(outing)
                    .first()
                    ?.animals
                    ?.get(id)
            }

        private fun List<AnimalOuting>.periodsFor(
            choice: Choice,
            calendar: ActivityCalendar,
        ): Periods {
            val kind = choice.kind
            val bars = if (kind == PeriodKind.YEAR) YEARS else BARS
            val all = totalsPer(kind, calendar, clock.now(), atLeast = bars)
            val chosen = all.indexOfFirst { it.start == choice.start }.takeIf { it >= 0 } ?: all.lastIndex
            // In pages, so that they do not move while the user looks at one after another.
            val until = maxOf(all.size - (all.lastIndex - chosen) / bars * bars, bars)
            val shown = all.subList(until - bars, until)
            return Periods(
                kind,
                shown,
                all[chosen],
                shownEnd = calendar.next(kind, shown.last().start),
                chosenEnd = calendar.next(kind, all[chosen].start),
                before = all.getOrNull(chosen - 1)?.start,
                after = all.getOrNull(chosen + 1)?.start,
            )
        }

        private data class Choice(
            val kind: PeriodKind = PeriodKind.WEEK,
            /** `null` for the current one. */
            val start: LocalDate? = null,
        )

        private companion object {
            /** So that a rotation does not start again. */
            const val LINGER_MS = 5_000L

            /** Three months of weeks, or a year of months. */
            const val BARS = 12
            const val YEARS = 5
        }
    }
