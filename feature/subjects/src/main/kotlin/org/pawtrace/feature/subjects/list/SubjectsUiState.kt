package org.pawtrace.feature.subjects.list

import androidx.compose.runtime.Immutable
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.SubjectGroup

@Immutable
data class SubjectsUiState(
    val isLoading: Boolean = true,
    /** Sorted by name, because the user looks for a certain one. Only those of [group], if there is one. */
    val subjects: List<SubjectStatus> = emptyList(),
    val groups: List<SubjectGroup> = emptyList(),
    /** `null` for all the animals. */
    val group: GroupId? = null,
)
