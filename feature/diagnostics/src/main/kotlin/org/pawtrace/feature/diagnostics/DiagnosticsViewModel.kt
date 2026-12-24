package org.pawtrace.feature.diagnostics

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
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.diagnostics.TrafficCapture
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject

/** Captures what the gateway sends, and saves it where the user says. */
@HiltViewModel
class DiagnosticsViewModel
    @Inject
    constructor(
        mesh: MeshGateway,
        private val gateways: GatewayRepository,
        private val choice: ConnectionChoice,
        private val capture: TrafficCapture,
        private val nodes: NodeRepository,
        private val dispatchers: DispatcherProvider,
    ) : ViewModel() {
        /** Null until the user saves the capture. */
        private val saving = MutableStateFlow<AppResult<Unit>?>(null)

        val state: StateFlow<DiagnosticsUiState> =
            combine(
                gateways.gateways,
                choice.current,
                mesh.connectionState,
                capture.state,
                saving,
            ) { saved, chosen, connection, capture, saving ->
                DiagnosticsUiState(
                    isLoading = false,
                    isDemo = (connection as? ConnectionState.Active)?.target is GatewayTarget.Simulated,
                    hasGateway = chosen.among(saved) != null,
                    capture = capture,
                    isSaved = saving is AppResult.Ok,
                    error = (saving as? AppResult.Err)?.error,
                )
            }.combine(nodes.nodes) { state, nodes -> state.copy(hiddenNodes = nodes.filter { it.hidden }) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, DiagnosticsUiState())

        fun onEvent(event: DiagnosticsUiEvent) {
            viewModelScope.launch {
                when (event) {
                    DiagnosticsUiEvent.StartClicked -> start()
                    DiagnosticsUiEvent.StopClicked -> capture.stop()
                    is DiagnosticsUiEvent.FileChosen -> saving.value = save(event.open)
                    DiagnosticsUiEvent.ErrorDismissed -> saving.value = null
                    is DiagnosticsUiEvent.ShowNodeClicked -> show(event.num)
                }
            }
        }

        /** It connects again, because the gateway introduces itself only at the beginning. */
        private suspend fun start() {
            val gateway = choice.current.value.among(gateways.gateways.first()) ?: return
            saving.value = null
            capture.start()
            choice.connect(gateway.id)
        }

        /** If it fails, the node stays in the list and the user can try again. */
        private suspend fun show(num: NodeNum) {
            nodes.setHidden(num, hidden = false)
        }

        private suspend fun save(open: () -> OutputStream?): AppResult<Unit> {
            val text = capture.read()
            return withContext(dispatchers.io) {
                try {
                    val file = open() ?: throw IOException("No file")
                    file.bufferedWriter().use { it.write(text) }
                    AppResult.Ok(Unit)
                } catch (_: IOException) {
                    AppResult.Err(AppError.Storage(SAVE))
                } catch (_: SecurityException) {
                    AppResult.Err(AppError.Storage(SAVE))
                }
            }
        }

        private companion object {
            const val SAVE = "save capture"
        }
    }
