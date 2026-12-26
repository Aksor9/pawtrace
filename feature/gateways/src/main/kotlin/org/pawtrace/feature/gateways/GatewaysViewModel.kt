package org.pawtrace.feature.gateways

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
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.component.PinAnswer
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodeFinder
import org.pawtrace.core.domain.mesh.NodePins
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
        mesh: MeshGateway,
        private val gateways: GatewayRepository,
        private val choice: ConnectionChoice,
        private val pins: NodePins,
        profile: ProtocolProfile,
    ) : ViewModel() {
        private val finder = NodeFinder(viewModelScope, mesh, profile)
        private val error = MutableStateFlow<AppError?>(null)
        private val pin = MutableStateFlow<GatewayPin?>(null)

        val state: StateFlow<GatewaysUiState> =
            combine(
                gateways.gateways,
                choice.current,
                mesh.connectionState,
                finder.search,
                combine(error, pin, ::Pair),
            ) {
                saved,
                chosen,
                connection,
                search,
                (error, pin),
                ->
                val current = chosen.among(saved)
                GatewaysUiState(
                    isLoading = false,
                    isDemo = (connection as? ConnectionState.Active)?.target is GatewayTarget.Simulated,
                    saved = saved.map { SavedGateway(it, connection.takeIf { _ -> it.id == current?.id }) },
                    search = search,
                    usualPort = profile.tcpPort,
                    error = error,
                    pin = pin,
                )
            }.stateIn(viewModelScope, SharingStarted.Eagerly, GatewaysUiState())

        fun onEvent(event: GatewaysUiEvent) {
            when (event) {
                GatewaysUiEvent.SearchClicked -> {
                    finder.start()
                }

                GatewaysUiEvent.StopSearchClicked -> {
                    finder.stop()
                }

                is GatewaysUiEvent.NearbyClicked -> {
                    finder.stop()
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

                is GatewaysUiEvent.PinAsked -> {
                    showPin(event)
                }

                GatewaysUiEvent.PinHidden -> {
                    pin.value = null
                }

                GatewaysUiEvent.ErrorDismissed -> {
                    error.value = null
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

        private fun showPin(asked: GatewaysUiEvent.PinAsked) {
            viewModelScope.launch {
                val gateway = gateways.gateways.first().find { it.id == asked.id } ?: return@launch
                val known = if (asked.isOwner) pins.at(gateway.target.address) else null
                pin.value =
                    GatewayPin(
                        gateway.displayName,
                        when {
                            !asked.isOwner -> PinAnswer.NoLock
                            known == null -> PinAnswer.Unknown
                            else -> PinAnswer.Known(known)
                        },
                    )
            }
        }

        private fun store(action: suspend () -> AppResult<Unit>) {
            viewModelScope.launch { error.value = (action() as? AppResult.Err)?.error }
        }
    }
