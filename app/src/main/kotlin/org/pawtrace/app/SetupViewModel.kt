package org.pawtrace.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.pawtrace.app.world.Worlds
import javax.inject.Inject

/** Whether the user has to connect their node before seeing the map (UJ-01). The demo has its own. */
@HiltViewModel
class SetupViewModel
    @Inject
    constructor(
        worlds: Worlds,
    ) : ViewModel() {
        private val mutableIsNeeded = MutableStateFlow<Boolean?>(null)

        /** Null until it is known. It does not change when the node is saved: the user goes on when they want. */
        val isNeeded: StateFlow<Boolean?> = mutableIsNeeded.asStateFlow()

        init {
            val world = worlds.current
            viewModelScope.launch {
                mutableIsNeeded.value =
                    !world.isSimulated &&
                    world.storage.gateways.gateways
                        .first()
                        .isEmpty()
            }
        }

        fun onDone() {
            mutableIsNeeded.value = false
        }
    }
