package org.pawtrace.feature.settings.protocol

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfiles
import org.pawtrace.core.domain.protocol.withField
import javax.inject.Inject
import kotlin.time.Instant

/** How the app talks to the nodes, for a firmware that is not the usual one (RF-CFG-05). */
@HiltViewModel
class ProtocolViewModel
    @Inject
    constructor(
        private val profiles: ProtocolProfiles,
        private val files: TextFiles,
        private val clock: Clock,
    ) : ViewModel() {
        private val progress = MutableStateFlow<ProtocolProgress>(ProtocolProgress.None)

        val state: StateFlow<ProtocolUiState> =
            combine(profiles.chosen, progress) { chosen, progress ->
                ProtocolUiState.Content(chosen, isForNextStart = chosen != profiles.inUse, progress)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, ProtocolUiState.Loading)

        /** For the name of a file. */
        val now: Instant get() = clock.now()

        fun onEvent(event: ProtocolUiEvent) {
            viewModelScope.launch {
                val result = handle(event)
                progress.value =
                    when {
                        result is AppResult.Err -> ProtocolProgress.Failed(result.error, event)
                        event is ProtocolUiEvent.FileChosen -> ProtocolProgress.Saved
                        else -> ProtocolProgress.None
                    }
            }
        }

        private suspend fun handle(event: ProtocolUiEvent): AppResult<Unit> =
            when (event) {
                is ProtocolUiEvent.Changed -> {
                    val changed = profiles.chosen.first().withField(event.name, event.text)
                    changed.flatMap { profiles.choose(it) }
                }

                is ProtocolUiEvent.FilePicked -> {
                    val read = files.read(event.address).flatMap(ProtocolProfile::fromJson)
                    read.flatMap { profiles.choose(it) }
                }

                is ProtocolUiEvent.FileChosen -> {
                    files.write(event.address, profiles.chosen.first().toJson())
                }

                is ProtocolUiEvent.ResetConfirmed -> {
                    profiles.reset()
                }
            }
    }
