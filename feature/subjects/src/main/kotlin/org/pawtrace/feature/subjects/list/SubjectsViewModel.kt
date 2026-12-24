package org.pawtrace.feature.subjects.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.model.GroupId
import javax.inject.Inject

@HiltViewModel
class SubjectsViewModel
    @Inject
    constructor(
        monitor: SubjectStatusMonitor,
        subjects: SubjectRepository,
    ) : ViewModel() {
        private val chosen = MutableStateFlow<GroupId?>(null)

        val state: StateFlow<SubjectsUiState> =
            combine(monitor.statuses, subjects.groups, chosen) { statuses, groups, chosen ->
                // The group can be deleted in the meantime.
                val group = groups.find { it.id == chosen }
                SubjectsUiState(
                    isLoading = false,
                    subjects = if (group == null) statuses else statuses.filter { it.subject.id in group.members },
                    groups = groups,
                    group = group?.id,
                )
                // It stops when nobody looks, because it works at every tick of the clock.
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), SubjectsUiState())

        /** Shows only the animals of a group, or all of them again (RF-ANI-04). */
        fun onGroupClick(id: GroupId) = chosen.update { current -> if (current == id) null else id }

        private companion object {
            /** Long enough to turn the phone. */
            const val LINGER_MS = 5000L
        }
    }
