package org.pawtrace.feature.subjects.archive

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.Subject
import javax.inject.Inject

@Immutable
data class ArchiveUiState(
    val isLoading: Boolean = true,
    /** Sorted by name. */
    val subjects: List<Subject> = emptyList(),
)

/** The animals that the user has archived (RF-ANI-05). */
@HiltViewModel
class ArchiveViewModel
    @Inject
    constructor(
        subjects: SubjectRepository,
    ) : ViewModel() {
        val state: StateFlow<ArchiveUiState> =
            subjects.subjects
                .map { all -> ArchiveUiState(isLoading = false, all.filter { it.archived }) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, ArchiveUiState())
    }
