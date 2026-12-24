package org.pawtrace.feature.subjects.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import javax.inject.Inject

@HiltViewModel
class SubjectsViewModel
    @Inject
    constructor(
        monitor: SubjectStatusMonitor,
    ) : ViewModel() {
        val state: StateFlow<SubjectsUiState> =
            monitor.statuses
                .map { SubjectsUiState(isLoading = false, subjects = it) }
                // It stops when nobody looks, because it works at every tick of the clock.
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), SubjectsUiState())

        private companion object {
            /** Long enough to turn the phone. */
            const val LINGER_MS = 5000L
        }
    }
