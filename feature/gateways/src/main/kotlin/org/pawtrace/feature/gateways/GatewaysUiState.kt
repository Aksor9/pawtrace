package org.pawtrace.feature.gateways

import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.component.PinAnswer
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeSearch
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId

data class GatewaysUiState(
    val isLoading: Boolean = true,
    /** In the demo there is nothing to connect. */
    val isDemo: Boolean = false,
    val saved: List<SavedGateway> = emptyList(),
    val search: NodeSearch = NodeSearch(),
    /** The port that a node uses, unless somebody changed it. */
    val usualPort: Int = 0,
    /** Something could not be saved. */
    val error: AppError? = null,
    val pin: GatewayPin? = null,
)

data class SavedGateway(
    val gateway: Gateway,
    /** Null for those that the app is not using. */
    val connection: ConnectionState? = null,
)

/** The user wants to see it, for example to connect another phone. */
data class GatewayPin(
    val name: String,
    val answer: PinAnswer,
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

    data class PinAsked(
        val id: GatewayId,
        /** The phone knows that its owner asks. If not, it is because it has no lock. */
        val isOwner: Boolean,
    ) : GatewaysUiEvent

    data object PinHidden : GatewaysUiEvent

    data object ErrorDismissed : GatewaysUiEvent
}
