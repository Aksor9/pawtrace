package org.pawtrace.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.app.world.Worlds
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.UsageProfile
import javax.inject.Inject

/** What the user does before seeing the map for the first time (UJ-01). */
enum class SetupStep {
    /** What the app is for, which changes the usual values. */
    USAGE,
    GATEWAY,
    DONE,
}

/** Which of the first steps the user is in. The demo has none. */
@HiltViewModel
class SetupViewModel
    @Inject
    constructor(
        worlds: Worlds,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val mutableStep = MutableStateFlow<SetupStep?>(null)

        /** Null until it is known. It does not change when the node is saved: the user goes on when they want. */
        val step: StateFlow<SetupStep?> = mutableStep.asStateFlow()

        init {
            val world = worlds.current
            viewModelScope.launch {
                val hasGateway =
                    world.storage.gateways.gateways
                        .first()
                        .isNotEmpty()
                val now = settings.settings.first()
                mutableStep.value =
                    when {
                        world.isSimulated || hasGateway || now[Defaults.UI_SETUP_DONE] -> SetupStep.DONE
                        now[Defaults.UI_USAGE_PROFILE] == UsageProfile.CUSTOM -> SetupStep.USAGE
                        else -> SetupStep.GATEWAY
                    }
            }
        }

        /** The user goes on, also without having done anything. After the last step, the app does not ask again. */
        fun onNext() {
            mutableStep.update { if (it == SetupStep.USAGE) SetupStep.GATEWAY else SetupStep.DONE }
            if (step.value == SetupStep.DONE) {
                // If it cannot be stored, the only harm is that the app asks again the next time.
                viewModelScope.launch { settings.set(Defaults.UI_SETUP_DONE, true) }
            }
        }
    }
