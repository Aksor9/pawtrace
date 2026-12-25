package org.pawtrace.feature.share.restore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.backup.Backups
import org.pawtrace.core.domain.backup.OpenBackup
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.share.Unlocking
import org.pawtrace.feature.share.restore.RestoreUiState.Locked
import org.pawtrace.feature.share.restore.RestoreUiState.Review
import org.pawtrace.feature.share.restore.RestoreUiState.Start
import javax.inject.Inject

/** Puts back what a file has, once the user has seen what it is. */
@HiltViewModel
class RestoreViewModel
    @Inject
    constructor(
        private val backups: Backups,
        settings: SettingsRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val screen = MutableStateFlow<RestoreUiState>(Start())
        private var address = ""
        private var backup: OpenBackup? = null

        /** A password takes time to try, and the user can go on to something else in the meantime. */
        private var opening: Job? = null

        val state: StateFlow<RestoreUiState> =
            combine(settings.settings, screen) { settings, screen ->
                if (settings[Defaults.DEMO_ANIMAL_SOURCE] == AnimalSource.SIMULATOR) RestoreUiState.Demo else screen
            }.stateIn(viewModelScope, SharingStarted.Eagerly, RestoreUiState.Loading)

        fun onEvent(event: RestoreUiEvent) {
            when (event) {
                is RestoreUiEvent.FileChosen -> {
                    address = event.address
                    open(password = null, before = Start(isReading = true)) { Start(error = it) }
                }

                is RestoreUiEvent.PasswordChanged -> {
                    show(Locked(Unlocking(event.password)))
                }

                is RestoreUiEvent.PasswordConfirmed -> {
                    unlock()
                }

                is RestoreUiEvent.RestoreClicked -> {
                    restore()
                }

                is RestoreUiEvent.Cancelled -> {
                    // Leaving in the middle would hide whether it has gone well.
                    if ((screen.value as? Review)?.isRestoring != true) show(Start())
                }
            }
        }

        private fun unlock() {
            val asked = (screen.value as? Locked)?.unlocking
            if (asked == null || asked.isOpening) return
            open(asked.password, before = Locked(asked.copy(isOpening = true, error = null))) {
                Locked(asked.copy(isOpening = false, error = it))
            }
        }

        /** What was being opened no longer counts. */
        private fun show(next: RestoreUiState) {
            opening?.cancel()
            screen.value = next
        }

        private fun open(
            password: Secret?,
            before: RestoreUiState,
            onFailed: (AppError) -> RestoreUiState,
        ) {
            show(before)
            opening =
                viewModelScope.launch {
                    screen.value =
                        when (val result = backups.open(address, password?.revealText())) {
                            is AppResult.Ok -> {
                                backup = result.value
                                Review(result.value.summary())
                            }

                            is AppResult.Err -> {
                                if (result.error == AppError.PasswordNeeded) Locked() else onFailed(result.error)
                            }
                        }
                }
        }

        private fun restore() {
            val asked = screen.value as? Review
            val open = backup
            if (asked == null || open == null || asked.isRestoring) return
            screen.value = asked.copy(isRestoring = true, error = null)
            viewModelScope.launch {
                screen.value =
                    when (val result = backups.restore(open)) {
                        is AppResult.Ok -> RestoreUiState.Restored
                        is AppResult.Err -> asked.copy(isRestoring = false, error = result.error)
                    }
            }
        }

        private fun OpenBackup.summary() =
            BackupSummary(
                createdAt = content.createdAt,
                now = clock.now(),
                animals = content.animals.size,
                knownAnimals = knownAnimals,
                gateways = content.gateways.size,
                alerts = content.rules.size,
                zones = content.zones.size,
                markers = content.markers.size,
                mapSources = content.mapSources.size,
                history = if (content.hasHistory) HistorySummary(outings, positions) else null,
                channel = content.secrets.channel?.name,
                replacedChannel = replacedChannel,
            )
    }
