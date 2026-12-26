package org.pawtrace.feature.gateways

import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.model.GatewayId

/** What the screen can ask for. */
internal class GatewaysActions(
    val onEvent: (GatewaysUiEvent) -> Unit,
    /** Does what an error suggests, and then what the user wanted, if it could be done. */
    val solve: (SuggestedAction, retry: GatewaysUiEvent) -> Unit,
    val openDialog: (GatewaysDialog) -> Unit,
    /** After the lock of the phone. */
    val askPin: (GatewayId) -> Unit,
)
