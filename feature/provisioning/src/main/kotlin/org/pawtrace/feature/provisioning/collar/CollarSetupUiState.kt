package org.pawtrace.feature.provisioning.collar

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeSearch
import org.pawtrace.core.domain.provisioning.CollarCheck
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.domain.provisioning.NodeChange
import org.pawtrace.core.domain.provisioning.Readiness
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.core.model.NodeNum

/** The steps of the setup of a collar, one on each screen (UJ-02). */
sealed interface CollarSetupUiState {
    data object Loading : CollarSetupUiState

    /** Something has to be done before. */
    data class Blocked(
        val reason: Readiness,
    ) : CollarSetupUiState

    data class Search(
        val nodes: NodeSearch,
        /** The app could not talk to the last collar that the user chose. */
        val failure: AppError? = null,
    ) : CollarSetupUiState

    data class Connecting(
        val name: String,
        val connection: ConnectionState,
    ) : CollarSetupUiState

    /** What will be different in the collar, before anything is written. */
    data class Review(
        val name: String,
        val isNameValid: Boolean,
        val model: String?,
        val plan: SetupPlan,
        /** How it can be left, besides as a new one. The first one can be its own. */
        val copies: List<CollarCopy> = emptyList(),
        /** The one of [copies] that the [plan] comes from, or `null` if it comes from the settings. */
        val copy: CollarCopy? = null,
        /** Somebody has reset it, and the first one of [copies] says how it was. */
        val isLost: Boolean = false,
        /** The last write failed. */
        val error: AppError? = null,
    ) : CollarSetupUiState

    data class Working(
        val step: WorkStep,
    ) : CollarSetupUiState

    /** Whether the collar works, seen from the node of the user. */
    data class Checking(
        val collar: NodeNum,
        val name: String,
        val check: CollarCheck,
        /** What the collar did not keep. */
        val missing: List<NodeChange> = emptyList(),
        val isWorn: Boolean = false,
        /** There is an animal that could wear it. */
        val hasAnimals: Boolean = false,
    ) : CollarSetupUiState
}

enum class WorkStep {
    /** The app can not leave the collar with half of the changes. */
    WRITING,
    RESTARTING,

    /** The collar has everything, and the app is on its way back to the node of the user. */
    RETURNING,
}

sealed interface CollarSetupUiEvent {
    /** The user comes back, perhaps from doing what was missing. */
    data object Shown : CollarSetupUiEvent

    data object SearchClicked : CollarSetupUiEvent

    data object StopSearchClicked : CollarSetupUiEvent

    data class NodeChosen(
        val node: NearbyGateway,
        /** For the screen, because some nodes do not say theirs. */
        val name: String,
    ) : CollarSetupUiEvent

    /** Back to the search, without having written anything. */
    data object CancelClicked : CollarSetupUiEvent

    data class NameChanged(
        val name: String,
    ) : CollarSetupUiEvent

    /** The [copy] to leave the collar as it says, or `null` to leave it as a new one. */
    data class CopyChosen(
        val copy: CollarCopy?,
    ) : CollarSetupUiEvent

    /** Also to try again. */
    data object WriteClicked : CollarSetupUiEvent

    data object LookAgainClicked : CollarSetupUiEvent

    data object AnotherClicked : CollarSetupUiEvent
}
