package org.pawtrace.feature.share.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.backup.Backups
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.share.isShortPassword
import javax.inject.Inject
import kotlin.time.Instant

/** Saves in a file what another phone needs to work as this one. */
@HiltViewModel
class BackupViewModel
    @Inject
    constructor(
        private val backups: Backups,
        settings: SettingsRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val form = MutableStateFlow(BackupUiState.Ready())

        /** `false` when the answer is for another life of the app, which had another password. */
        private var hasAskedForFile = false

        val state: StateFlow<BackupUiState> =
            combine(settings.settings, form) { settings, form ->
                if (settings[Defaults.DEMO_ANIMAL_SOURCE] == AnimalSource.SIMULATOR) BackupUiState.Demo else form
            }.stateIn(viewModelScope, SharingStarted.Eagerly, BackupUiState.Loading)

        /** For the name of the file. */
        val now: Instant get() = clock.now()

        fun onEvent(event: BackupUiEvent) {
            when (event) {
                is BackupUiEvent.HistorySwitched -> choose { copy(withHistory = event.withHistory) }
                is BackupUiEvent.PasswordChanged -> choose { copy(password = event.password) }
                is BackupUiEvent.LockMissing -> show(BackupProgress.LockMissing)
                is BackupUiEvent.FileAsked -> hasAskedForFile = true
                is BackupUiEvent.FileChosen -> save(event.address)
            }
        }

        /** What has been saved was something else. */
        private fun choose(change: BackupUiState.Ready.() -> BackupUiState.Ready) =
            form.update { if (it.isWorking) it else it.change().copy(progress = BackupProgress.None) }

        private fun show(progress: BackupProgress) = form.update { it.copy(progress = progress) }

        private fun save(address: String) {
            val asked = form.value
            when {
                !hasAskedForFile -> {
                    show(BackupProgress.Interrupted)
                }

                !asked.isWorking && !asked.password.isShortPassword -> {
                    show(BackupProgress.Working)
                    viewModelScope.launch {
                        val password = asked.password.revealText().ifEmpty { null }
                        show(
                            when (val result = backups.save(address, asked.withHistory, password)) {
                                is AppResult.Ok -> BackupProgress.Saved
                                is AppResult.Err -> BackupProgress.Failed(result.error)
                            },
                        )
                    }
                }
            }
        }

        private val BackupUiState.Ready.isWorking: Boolean get() = progress is BackupProgress.Working
    }
