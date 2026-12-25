package org.pawtrace.feature.provisioning.access

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.designsystem.component.PinAnswer
import org.pawtrace.core.domain.freshness.FreshnessTicker
import org.pawtrace.core.domain.mesh.NodePins
import org.pawtrace.core.domain.provisioning.CollarAccessControl
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.model.NodeNum

/** Which gateways a collar obeys (RF-EXP-05), and who can reach it by Bluetooth (RF-PRV-08). */
@HiltViewModel(assistedFactory = CollarAccessViewModel.Factory::class)
class CollarAccessViewModel
    @AssistedInject
    constructor(
        /** As in [NodeNum]. */
        @Assisted number: Long,
        private val control: CollarAccessControl,
        private val pins: NodePins,
        settings: SettingsRepository,
        clock: Clock,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(number: Long): CollarAccessViewModel
        }

        private val collar = NodeNum(number)
        private val error = MutableStateFlow<AppError?>(null)
        private val pin = MutableStateFlow<PinAnswer?>(null)

        val state: StateFlow<CollarAccessUiState> =
            combine(
                control.access(collar),
                FreshnessTicker(clock, settings.settings).ticks,
                error,
                pin,
            ) { access, _, error, pin ->
                CollarAccessUiState.Ready(access, clock.now(), error, pin)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), CollarAccessUiState.Loading)

        init {
            // What is known has its age, and each question takes some of what the radio can say.
            viewModelScope.launch {
                if (control.access(collar).first().administrators == null) order { control.ask(collar) }
            }
        }

        fun onEvent(event: CollarAccessUiEvent) {
            viewModelScope.launch {
                when (event) {
                    is CollarAccessUiEvent.AskClicked -> order { control.ask(collar) }
                    is CollarAccessUiEvent.AddConfirmed -> order { control.add(collar, event.key) }
                    is CollarAccessUiEvent.RemoveConfirmed -> order { control.remove(collar, event.key) }
                    is CollarAccessUiEvent.AskBluetoothClicked -> order { control.askBluetooth(collar) }
                    is CollarAccessUiEvent.BluetoothChosen -> order { control.turnBluetooth(collar, event.isOn) }
                    is CollarAccessUiEvent.PinAsked -> pin.value = answer(event.isOwner)
                    is CollarAccessUiEvent.PinHidden -> pin.value = null
                }
            }
        }

        private suspend fun answer(isOwner: Boolean): PinAnswer {
            if (!isOwner) return PinAnswer.NoLock
            return pins.read(collar).getOrNull()?.let { PinAnswer.Known(it.pin) } ?: PinAnswer.Unknown
        }

        private suspend fun order(send: suspend () -> AppResult<Unit>) {
            error.value = (send() as? AppResult.Err)?.error
        }

        private companion object {
            /** Long enough to turn the phone. */
            const val LINGER_MS = 5000L
        }
    }
