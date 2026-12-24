package org.pawtrace.feature.subjects.groups

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectGroup
import javax.inject.Inject

@Immutable
data class GroupsUiState(
    val isLoading: Boolean = true,
    val groups: List<SubjectGroup> = emptyList(),
    /** Who can be in a group, by name. The archived ones stay in theirs, but they are not shown. */
    val subjects: List<Subject> = emptyList(),
    val error: AppError? = null,
) {
    fun namesIn(group: SubjectGroup): List<String> = subjects.filter { it.id in group.members }.map { it.name }
}

sealed interface GroupsUiEvent {
    /** What the user asks to store. */
    sealed interface Change : GroupsUiEvent

    /** New or changed. */
    data class Saved(
        val group: SubjectGroup,
    ) : Change

    data class Deleted(
        val id: GroupId,
    ) : Change

    /** The change that failed, once more. */
    data object Retried : GroupsUiEvent
}

/** Groups of animals, to see only some of them and to share rules (RF-ANI-04). */
@HiltViewModel
class GroupsViewModel
    @Inject
    constructor(
        private val subjects: SubjectRepository,
    ) : ViewModel() {
        private class Failure(
            val change: GroupsUiEvent.Change,
            val error: AppError,
        )

        private val failure = MutableStateFlow<Failure?>(null)

        val state: StateFlow<GroupsUiState> =
            combine(subjects.groups, subjects.subjects, failure) { groups, all, failure ->
                GroupsUiState(isLoading = false, groups, all.filterNot { it.archived }, failure?.error)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, GroupsUiState())

        fun onEvent(event: GroupsUiEvent) {
            val change = event as? GroupsUiEvent.Change ?: failure.value?.change ?: return
            viewModelScope.launch {
                val result =
                    when (change) {
                        is GroupsUiEvent.Saved -> subjects.saveGroup(change.group)
                        is GroupsUiEvent.Deleted -> subjects.deleteGroup(change.id)
                    }
                failure.value = (result as? AppResult.Err)?.let { Failure(change, it.error) }
            }
        }
    }
