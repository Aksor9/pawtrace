package org.pawtrace.feature.outings.summary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.freshness.FreshnessTicker
import org.pawtrace.core.domain.outing.OutingJournal
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.OutingId
import org.pawtrace.feature.outings.route.OutingMap
import org.pawtrace.feature.outings.route.OutingMaps

/** What happened in one outing (RF-SAL-03). It also works while the outing goes on. */
@HiltViewModel(assistedFactory = SummaryViewModel.Factory::class)
class SummaryViewModel
    @AssistedInject
    constructor(
        @Assisted id: String,
        journal: OutingJournal,
        private val outings: OutingRepository,
        maps: OutingMaps,
        settings: SettingsRepository,
        clock: Clock,
        dispatchers: DispatcherProvider,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(id: String): SummaryViewModel
        }

        private val id = OutingId(id)
        private val error = MutableStateFlow<AppError?>(null)
        private val closing = Channel<SummaryUiEffect>(Channel.CONFLATED)
        val effects: Flow<SummaryUiEffect> = closing.receiveAsFlow()

        val state: StateFlow<SummaryUiState> =
            combine(
                journal.summary(this.id).onEach { if (it == null) closing.send(SummaryUiEffect.Close) },
                maps.of(this.id).onStart { emit(OutingMap()) },
                settings.settings,
                error,
                FreshnessTicker(clock, settings.settings).ticks,
            ) { summary, map, settings, error, now ->
                summary?.let { SummaryUiState.Content(it, now, map, settings[Defaults.UI_UNITS], error) }
                    ?: SummaryUiState.Loading
            }
                // Thousands of positions of each animal.
                .flowOn(dispatchers.default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), SummaryUiState.Loading)

        fun onEvent(event: SummaryUiEvent) {
            when (event) {
                is SummaryUiEvent.DeleteConfirmed -> delete()
            }
        }

        /** The screen closes when the outing is gone. */
        private fun delete() {
            viewModelScope.launch { error.value = (outings.delete(id) as? AppResult.Err)?.error }
        }
    }

/** So that a rotation does not start again. */
private const val LINGER_MS = 5_000L
