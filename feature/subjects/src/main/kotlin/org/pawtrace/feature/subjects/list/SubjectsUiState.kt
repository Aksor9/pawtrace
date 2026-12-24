package org.pawtrace.feature.subjects.list

import androidx.compose.runtime.Immutable
import org.pawtrace.core.domain.tracking.SubjectStatus

@Immutable
data class SubjectsUiState(
    val isLoading: Boolean = true,
    /** Sorted by name, because the user looks for a certain one. */
    val subjects: List<SubjectStatus> = emptyList(),
)
