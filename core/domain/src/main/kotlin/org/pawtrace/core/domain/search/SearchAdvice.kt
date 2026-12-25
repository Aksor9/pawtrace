package org.pawtrace.core.domain.search

import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** What the user can do now to find an animal (RF-GUI-04). */
public enum class SearchAdvice {
    /** Without the gateway nothing arrives. */
    CONNECT,

    /** From a high place the radio reaches much further. */
    CLIMB,
    GO_TO_LAST_POSITION,

    /** The user is where the animal was, so it went on. */
    FOLLOW_ITS_WAY,

    /** The user is where the animal is or was, within the error of both GPS. */
    LOOK_AROUND,
    RING,

    /** Close to the animal, the signal says more than the GPS. */
    FOLLOW_SIGNAL,
}

/**
 * The most useful first.
 *
 * @param usual a silence of its collar that is not strange.
 */
internal fun AnimalSight.adviceWith(
    usual: Duration,
    settings: AppSettings,
): List<SearchAdvice> {
    val patience = maxOf(settings[Defaults.SEARCH_SILENCE_MIN].minutes, usual)
    val isSilent = lastHeardAt?.let { now - it >= patience } != false
    return when {
        !isConnected -> listOf(SearchAdvice.CONNECT)
        controls == null -> emptyList()
        isSilent -> whenSilent()
        else -> whenHeard(settings)
    }
}

private fun AnimalSight.whenSilent(): List<SearchAdvice> =
    listOfNotNull(
        SearchAdvice.CLIMB,
        when {
            status.position == null -> null
            !isThere -> SearchAdvice.GO_TO_LAST_POSITION
            movement is Movement.Towards -> SearchAdvice.FOLLOW_ITS_WAY
            else -> SearchAdvice.LOOK_AROUND
        },
    )

private fun AnimalSight.whenHeard(settings: AppSettings): List<SearchAdvice> {
    val direct = signal as? CollarSignal.Direct
    val isNear = distanceM?.let { it <= settings[Defaults.SEARCH_NEAR_DISTANCE_M] } == true
    if (!isNear && direct?.isStrong != true) return emptyList()
    return listOfNotNull(
        SearchAdvice.RING.takeIf { controls?.hasBuzzer == true },
        SearchAdvice.FOLLOW_SIGNAL.takeIf { direct != null },
        SearchAdvice.LOOK_AROUND.takeIf { isThere },
    )
}
