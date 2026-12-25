package org.pawtrace.feature.outings.range

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.range.RangeBook
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.OutingId

/** How far each collar was heard in an outing (RF-DIA-03). */
@HiltViewModel(assistedFactory = RangeViewModel.Factory::class)
class RangeViewModel
    @AssistedInject
    constructor(
        /** `null` for the last one. */
        @Assisted outing: String?,
        book: RangeBook,
        subjects: SubjectRepository,
        settings: SettingsRepository,
        regions: MapRegionStore,
        dispatchers: DispatcherProvider,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(outing: String?): RangeViewModel
        }

        val state: StateFlow<RangeUiState> =
            combine(
                book.report(outing?.let(::OutingId)),
                subjects.subjects,
                settings.settings,
                regions.regions,
            ) { report, animals, settings, maps ->
                val units = settings[Defaults.UI_UNITS]
                val tests =
                    animals
                        .mapNotNull { subject -> report?.animals?.get(subject.id)?.let { subject to it } }
                        .map { (subject, test) -> RangeOf(subject, test, RangeCharts.of(test, units)) }
                        .sortedWith(MOST_HEARD)
                if (report == null) RangeUiState.Empty else RangeUiState.Content(report.outing, tests, units, maps)
            }
                // Thousands of positions.
                .flowOn(dispatchers.default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), RangeUiState.Loading)
    }

/** Those that only another node heard have something to say too. */
private val MOST_HEARD =
    compareByDescending<RangeOf> { it.test.heard.size }.thenByDescending { it.test.run { repeated + unknown } }

/** So that a rotation does not start again. */
private const val LINGER_MS = 5_000L
