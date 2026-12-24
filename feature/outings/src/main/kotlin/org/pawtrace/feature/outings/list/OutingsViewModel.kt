package org.pawtrace.feature.outings.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.freshness.FreshnessTicker
import org.pawtrace.core.domain.outing.OutingKeeper
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.Subject
import javax.inject.Inject

/** The active outing and the past ones (RF-SAL-01). */
@HiltViewModel
class OutingsViewModel
    @Inject
    constructor(
        private val outings: OutingRepository,
        private val keeper: OutingKeeper,
        subjects: SubjectRepository,
        settings: SettingsRepository,
        clock: Clock,
    ) : ViewModel() {
        private val error = MutableStateFlow<AppError?>(null)
        private val summaries = Channel<OutingsUiEffect>(Channel.CONFLATED)
        val effects: Flow<OutingsUiEffect> = summaries.receiveAsFlow()

        val state: StateFlow<OutingsUiState> =
            combine(
                outings.outings,
                subjects.subjects,
                error,
                FreshnessTicker(clock, settings.settings).ticks,
            ) { all, subjects, error, now ->
                val (active, past) = all.map { it.toItem(subjects) }.partition { it.outing.isActive }
                OutingsUiState(isLoading = false, now, active.firstOrNull(), past, error)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), OutingsUiState())

        fun onEvent(event: OutingsUiEvent) {
            when (event) {
                is OutingsUiEvent.EndConfirmed -> end()
            }
        }

        private fun end() {
            viewModelScope.launch {
                val active = outings.active.first() ?: return@launch
                val result = keeper.finish(active)
                error.value = (result as? AppResult.Err)?.error
                if (result is AppResult.Ok) summaries.send(OutingsUiEffect.ShowSummary(active.id))
            }
        }
    }

private fun Outing.toItem(all: List<Subject>) =
    OutingItem(this, all.filter { it.id in subjects }.map { it.name }.sorted())

/** So that a rotation does not start again. */
private const val LINGER_MS = 5_000L
