package org.pawtrace.feature.gateways

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import javax.inject.Inject
import kotlin.uuid.Uuid

/**
 * Finds, saves and chooses gateways. It does not connect: it says which one the user wants, and whoever
 * keeps the connection in the background does the rest.
 */
@HiltViewModel
class GatewaysViewModel
    @Inject
    constructor(
        private val mesh: MeshGateway,
        private val gateways: GatewayRepository,
        private val choice: ConnectionChoice,
        private val profile: ProtocolProfile,
    ) : ViewModel() {
        private val search = MutableStateFlow(SearchUiState())
        private val error = MutableStateFlow<AppError?>(null)
        private var searching: Job? = null

        val state: StateFlow<GatewaysUiState> =
            combine(gateways.gateways, choice.current, mesh.connectionState, search, error) {
                saved,
                chosen,
                connection,
                search,
                error,
                ->
                val current = chosen.among(saved)
                GatewaysUiState(
                    isLoading = false,
                    isDemo = (connection as? ConnectionState.Active)?.target is GatewayTarget.Simulated,
                    saved = saved.map { SavedGateway(it, connection.takeIf { _ -> it.id == current?.id }) },
                    search = search,
                    usualPort = profile.tcpPort,
                    error = error,
                )
            }.stateIn(viewModelScope, SharingStarted.Eagerly, GatewaysUiState())

        fun onEvent(event: GatewaysUiEvent) {
            when (event) {
                GatewaysUiEvent.SearchClicked -> {
                    search()
                }

                GatewaysUiEvent.StopSearchClicked -> {
                    searching?.cancel()
                }

                is GatewaysUiEvent.NearbyClicked -> {
                    searching?.cancel()
                    use(event.gateway.target, event.gateway.name ?: event.fallbackName)
                }

                is GatewaysUiEvent.ConnectClicked -> {
                    choice.connect(event.id)
                }

                GatewaysUiEvent.DisconnectClicked -> {
                    choice.disconnect()
                }

                is GatewaysUiEvent.DefaultClicked -> {
                    setDefault(event.id)
                }

                is GatewaysUiEvent.ForgetConfirmed -> {
                    store { gateways.forget(event.id) }
                }

                is GatewaysUiEvent.AddressEntered -> {
                    use(GatewayTarget.Tcp(event.host, event.port), event.host)
                }

                GatewaysUiEvent.ErrorDismissed -> {
                    error.value = null
                }
            }
        }

        private fun search() {
            searching?.cancel()
            searching =
                viewModelScope.launch {
                    search.value = SearchUiState(isRunning = true, found = emptyList())
                    mesh
                        .search(profile)
                        .onCompletion { search.update { it.copy(isRunning = false) } }
                        .collect { result ->
                            search.update {
                                when (result) {
                                    is AppResult.Ok -> it.copy(found = result.value)
                                    is AppResult.Err -> SearchUiState(error = result.error)
                                }
                            }
                        }
                }
        }

        /** Saves it, unless it already is, and connects to it. */
        private fun use(
            target: GatewayTarget,
            name: String,
        ) = store {
            val known = gateways.gateways.first().find { it.target == target }
            val gateway = known ?: Gateway(GatewayId(Uuid.random().toString()), name, target)
            val saved = if (known == null) gateways.save(gateway) else AppResult.Ok(Unit)
            if (saved is AppResult.Ok) choice.connect(gateway.id)
            saved
        }

        private fun setDefault(id: GatewayId) =
            store {
                val gateway = gateways.gateways.first().find { it.id == id }
                if (gateway == null) AppResult.Ok(Unit) else gateways.save(gateway.copy(isDefault = true))
            }

        private fun store(action: suspend () -> AppResult<Unit>) {
            viewModelScope.launch { error.value = (action() as? AppResult.Err)?.error }
        }
    }
