package org.pawtrace.feature.gateways

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId

data class GatewaysUiState(
    val isLoading: Boolean = true,
    /** In the demo there is nothing to connect. */
    val isDemo: Boolean = false,
    val saved: List<SavedGateway> = emptyList(),
    val search: SearchUiState = SearchUiState(),
    /** The port that a node uses, unless somebody changed it. */
    val usualPort: Int = 0,
    /** Something could not be saved. */
    val error: AppError? = null,
)

data class SavedGateway(
    val gateway: Gateway,
    /** Null for those that the app is not using. */
    val connection: ConnectionState? = null,
)

data class SearchUiState(
    val isRunning: Boolean = false,
    /** Null until the first search. */
    val found: List<NearbyGateway>? = null,
    val error: AppError? = null,
)

sealed interface GatewaysUiEvent {
    data object SearchClicked : GatewaysUiEvent

    data object StopSearchClicked : GatewaysUiEvent

    data class NearbyClicked(
        val gateway: NearbyGateway,
        /** For a node that does not say its name. */
        val fallbackName: String,
    ) : GatewaysUiEvent

    /** Also to try again. */
    data class ConnectClicked(
        val id: GatewayId,
    ) : GatewaysUiEvent

    data object DisconnectClicked : GatewaysUiEvent

    data class DefaultClicked(
        val id: GatewayId,
    ) : GatewaysUiEvent

    data class ForgetConfirmed(
        val id: GatewayId,
    ) : GatewaysUiEvent

    data class AddressEntered(
        val host: String,
        val port: Int,
    ) : GatewaysUiEvent

    data object ErrorDismissed : GatewaysUiEvent
}
