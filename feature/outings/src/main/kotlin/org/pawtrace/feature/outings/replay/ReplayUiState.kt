package org.pawtrace.feature.outings.replay

import androidx.compose.runtime.Immutable
import org.pawtrace.core.domain.activity.OutingRoutes
import org.pawtrace.core.domain.activity.ReplayPlace
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** An outing seen again, at the pace that the user wants (RF-SAL-04). */
sealed interface ReplayUiState {
    data object Loading : ReplayUiState

    @Immutable
    data class Content(
        val animals: List<ReplayAnimal>,
        /** What is on the map all the time: the way of those that the user wants to see. */
        val routes: OutingRoutes,
        /** `null` if nobody knows where the user was at that [moment]. */
        val user: LatLonE7?,
        val whole: ClosedRange<Instant>,
        /** What the user wants to see of it. */
        val part: ClosedRange<Instant>,
        val moment: Instant,
        val isPlaying: Boolean = false,
        val speed: ReplaySpeed = ReplaySpeed(1),
        val units: Units = Units.METRIC,
        val regions: List<OfflineRegion> = emptyList(),
    ) : ReplayUiState {
        val isWhole: Boolean get() = part == whole
    }
}

/** How many [times] faster than it was. */
@Immutable
data class ReplaySpeed(
    val times: Int,
    val canBeSlower: Boolean = false,
    val canBeFaster: Boolean = false,
)

@Immutable
data class ReplayAnimal(
    val subject: Subject,
    val isShown: Boolean = true,
    /** `null` if nobody had heard it yet. */
    val place: ReplayPlace? = null,
    val fromUserM: Double? = null,
)

sealed interface ReplayUiEvent {
    data object PlayClicked : ReplayUiEvent

    /** The user does not look at it any more. */
    data object Left : ReplayUiEvent

    data class MomentChosen(
        val moment: Instant,
    ) : ReplayUiEvent

    data object SlowerClicked : ReplayUiEvent

    data object FasterClicked : ReplayUiEvent

    data class AnimalToggled(
        val id: SubjectId,
    ) : ReplayUiEvent

    /** The part starts at the moment that is on the screen. */
    data object FromHereClicked : ReplayUiEvent

    data object UntilHereClicked : ReplayUiEvent

    data object WholeClicked : ReplayUiEvent
}

sealed interface ReplayUiEffect {
    /** The outing does not exist any more. */
    data object Close : ReplayUiEffect
}
