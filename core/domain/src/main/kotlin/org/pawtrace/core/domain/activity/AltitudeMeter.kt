package org.pawtrace.core.domain.activity

/**
 * How much somebody goes up and down. The altitude of a GPS is much worse than its position, so it is smoothed
 * with the median of [window] of them, and a swing shorter than [hysteresisM] does not count.
 */
internal class AltitudeMeter(
    window: Int,
    private val hysteresisM: Int,
) {
    /** How many are looked at on each side. */
    private val side = window shr 1
    private val altitudesM = mutableListOf<Double>()

    /** How many of [altitudesM] are already in [swings], because nothing that arrives can change them. */
    private var settled = 0
    private var swings = Swings(hysteresisM)

    val climb: Climb? get() = upToNow().climb

    fun add(altitudeM: Double) {
        altitudesM += altitudeM
        while (settled + minOf(side, settled) <= altitudesM.lastIndex) {
            swings = swings.then(smoothed(settled))
            settled++
        }
    }

    /** What comes next is not after what there was. */
    fun cut() {
        swings = upToNow().ended()
        altitudesM.clear()
        settled = 0
    }

    private fun upToNow() = (settled..altitudesM.lastIndex).map(::smoothed).fold(swings, Swings::then)

    private fun smoothed(index: Int) = altitudesM.medianAround(index, side)
}

/**
 * Of as many as [side] on each side. Near the ends it looks at fewer, but always at as many on each side: otherwise a
 * slope would look shorter.
 */
internal fun List<Double>.medianAround(
    index: Int,
    side: Int,
): Double {
    val reach = minOf(side, index, lastIndex - index)
    return subList(index - reach, index + reach + 1).sorted()[reach]
}

/** Goes from one end to the other of each swing. */
internal data class Swings(
    private val hysteresisM: Int,
    private val gainM: Double = 0.0,
    private val lossM: Double = 0.0,
    private val lowestM: Double? = null,
    private val highestM: Double? = null,
    private val current: Swing? = null,
) {
    /** `null` without any altitude. */
    val climb: Climb?
        get() {
            val total = ended()
            return if (lowestM == null || highestM == null) {
                null
            } else {
                Climb(total.gainM, total.lossM, lowestM, highestM)
            }
        }

    fun then(altitudeM: Double): Swings {
        val next =
            copy(
                lowestM = minOf(lowestM ?: altitudeM, altitudeM),
                highestM = maxOf(highestM ?: altitudeM, altitudeM),
            )
        val swing = current ?: Swing.Flat(altitudeM, altitudeM)
        return when (swing) {
            is Swing.Flat -> next.copy(current = swing.then(altitudeM, hysteresisM))
            is Swing.Up -> next.up(swing, altitudeM)
            is Swing.Down -> next.down(swing, altitudeM)
        }
    }

    /** What comes next starts another one. */
    fun ended(): Swings =
        when (current) {
            is Swing.Up -> copy(gainM = gainM + current.heightM, current = null)
            is Swing.Down -> copy(lossM = lossM + current.heightM, current = null)
            is Swing.Flat, null -> copy(current = null)
        }

    private fun up(
        swing: Swing.Up,
        altitudeM: Double,
    ) = when {
        altitudeM >= swing.topM -> copy(current = swing.copy(topM = altitudeM))
        swing.topM - altitudeM < hysteresisM -> this
        else -> copy(gainM = gainM + swing.heightM, current = Swing.Down(swing.topM, altitudeM))
    }

    private fun down(
        swing: Swing.Down,
        altitudeM: Double,
    ) = when {
        altitudeM <= swing.bottomM -> copy(current = swing.copy(bottomM = altitudeM))
        altitudeM - swing.bottomM < hysteresisM -> this
        else -> copy(lossM = lossM + swing.heightM, current = Swing.Up(swing.bottomM, altitudeM))
    }
}

internal sealed interface Swing {
    /** Nobody knows yet if it goes up or down. */
    data class Flat(
        private val lowestM: Double,
        private val highestM: Double,
    ) : Swing {
        fun then(
            altitudeM: Double,
            hysteresisM: Int,
        ): Swing {
            val lowestM = minOf(lowestM, altitudeM)
            val highestM = maxOf(highestM, altitudeM)
            return when {
                highestM - lowestM < hysteresisM || highestM == lowestM -> Flat(lowestM, highestM)
                altitudeM == highestM -> Up(lowestM, highestM)
                else -> Down(highestM, lowestM)
            }
        }
    }

    data class Up(
        val bottomM: Double,
        val topM: Double,
    ) : Swing {
        val heightM get() = topM - bottomM
    }

    data class Down(
        val topM: Double,
        val bottomM: Double,
    ) : Swing {
        val heightM get() = topM - bottomM
    }
}
