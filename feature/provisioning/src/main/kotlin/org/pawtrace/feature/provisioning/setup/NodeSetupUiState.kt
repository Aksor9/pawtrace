package org.pawtrace.feature.provisioning.setup

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.SetupPlan

/** The connected node, and what a template would change in it. */
sealed interface NodeSetupUiState {
    data object Loading : NodeSetupUiState

    data object NotConnected : NodeSetupUiState

    /** The node did not say how it is. */
    data class Unread(
        val error: AppError,
    ) : NodeSetupUiState

    data class Content(
        /** `null` if it does not say it. */
        val name: String?,
        val model: String?,
        val template: NodeTemplate,
        val plan: SetupPlan,
        /** The nodes of the user have a private channel. Until then, the main channel of the node stays as it is. */
        val hasGroup: Boolean = false,
        /** Whoever knows its key can read its main channel. */
        val isChannelPublic: Boolean = false,
        /** Only if the node has none. */
        val region: RegionChoice? = null,
        /** After the changes, the node does not hear the collars that it hears now. */
        val leavesCollarsBehind: Boolean = false,
        val progress: SetupProgress = SetupProgress.None,
    ) : NodeSetupUiState
}

/** Only the user can say it: it depends on where the node is, and each place has its own law. */
data class RegionChoice(
    /** The countries of each one, by their ISO codes. */
    val options: Map<String, List<String>>,
    val chosen: String? = null,
)

/** How the last write goes. */
sealed interface SetupProgress {
    data object None : SetupProgress

    data object Writing : SetupProgress

    data object Restarting : SetupProgress

    /** The changes of the plan are now those that the node did not keep. */
    data object Done : SetupProgress

    data class Failed(
        val error: AppError,
    ) : SetupProgress

    /** They are saved, but the node did not answer afterwards. */
    data class Unchecked(
        val error: AppError,
    ) : SetupProgress

    val isBusy: Boolean get() = this is Writing || this is Restarting
}

sealed interface NodeSetupUiEvent {
    data object ReadAgainClicked : NodeSetupUiEvent

    data class TemplateChosen(
        val template: NodeTemplate,
    ) : NodeSetupUiEvent

    data class RegionChosen(
        val region: String,
    ) : NodeSetupUiEvent

    /** Also to try again. */
    data object WriteClicked : NodeSetupUiEvent

    data object CheckClicked : NodeSetupUiEvent
}
