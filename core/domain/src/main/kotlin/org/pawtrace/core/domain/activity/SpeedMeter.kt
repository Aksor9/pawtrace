package org.pawtrace.core.domain.activity

import kotlin.time.Duration

/** The highest speed, as the average of [size] stretches in a row, because one alone can be an error of the GPS. */
internal class SpeedMeter(
    private val size: Int,
) {
    private val window = ArrayDeque<Stretch>()
    private var highestKmh: Double? = null

    /** With fewer stretches than [size], which only count if there is nothing better. */
    private var roughKmh: Double? = null

    val maxKmh: Double? get() = highestKmh ?: maxOf(roughKmh, currentKmh)

    /** `null` if the window is empty. */
    private val currentKmh: Double?
        get() = window.takeIf { it.isNotEmpty() }?.averageKmh()

    fun add(stretch: Stretch) {
        window.addLast(stretch)
        if (window.size > size) window.removeFirst()
        if (window.size == size) highestKmh = maxOf(highestKmh, currentKmh)
    }

    /** What comes next is not after what there was. */
    fun cut() {
        roughKmh = maxOf(roughKmh, currentKmh)
        window.clear()
    }

    private fun maxOf(
        one: Double?,
        other: Double?,
    ): Double? = listOfNotNull(one, other).maxOrNull()
}

internal fun List<Stretch>.averageKmh(): Double {
    val duration = fold(Duration.ZERO) { sum, stretch -> sum + stretch.duration }
    return Stretch(sumOf { it.distanceM }, duration).speedKmh
}
