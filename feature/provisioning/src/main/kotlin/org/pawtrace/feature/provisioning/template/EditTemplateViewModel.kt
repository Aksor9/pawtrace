package org.pawtrace.feature.provisioning.template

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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.repository.SettingsRepository

/** Edits what a template writes (RF-PRV-01). */
@HiltViewModel(assistedFactory = EditTemplateViewModel.Factory::class)
class EditTemplateViewModel
    @AssistedInject
    constructor(
        @Assisted private val template: NodeTemplate,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(template: NodeTemplate): EditTemplateViewModel
        }

        private val error = MutableStateFlow<AppError?>(null)

        /** The changes are saved in the order in which the user makes them. */
        private val saving = Mutex()

        val state: StateFlow<EditTemplateUiState> =
            combine(settings.settings, error) { settings, error -> EditTemplateUiState(template, settings, error) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, EditTemplateUiState(template))

        fun onEvent(event: EditTemplateUiEvent) {
            viewModelScope.launch {
                val result = saving.withLock { save(event) }
                error.value = (result as? AppResult.Err)?.error
            }
        }

        private suspend fun save(event: EditTemplateUiEvent): AppResult<Unit> =
            when (event) {
                is EditTemplateUiEvent.FieldSwitched -> {
                    val before = settings.settings.first()[template.written]
                    val after = if (event.isWritten) before + event.field else before - event.field
                    settings.set(template.written, after)
                }

                is EditTemplateUiEvent.ValueChanged<*> -> {
                    save(event)
                }

                is EditTemplateUiEvent.ResetConfirmed -> {
                    reset()
                }

                is EditTemplateUiEvent.ErrorDismissed -> {
                    AppResult.Ok(Unit)
                }
            }

        private suspend fun <T : Any> save(change: EditTemplateUiEvent.ValueChanged<T>): AppResult<Unit> =
            settings.set(change.setting, change.value)

        private suspend fun reset(): AppResult<Unit> {
            template.settings.forEach { setting ->
                val result = settings.reset(setting)
                if (result is AppResult.Err) return result
            }
            return AppResult.Ok(Unit)
        }
    }
