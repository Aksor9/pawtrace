package org.pawtrace.core.domain.range

import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** How well each collar was heard in an outing, next to how far it was (RF-DIA-03). */
public data class RangeReport(
    public val outing: Outing,
    /** Those of all the animals of the outing, also of the ones whose activity does not count. */
    public val animals: Map<SubjectId, RangeTest>,
)

/** What an outing says about the range of a collar. */
public data class RangeTest(
    /** In order. */
    public val heard: List<HeardAt> = emptyList(),
    /** Positions that came through another node, so their signal is that of the node. */
    public val repeated: Int = 0,
    /** Positions without the signal, or of a moment when nobody knows how far the collar was. */
    public val unknown: Int = 0,
) {
    public val farthest: HeardAt? get() = heard.maxByOrNull { it.distanceM }

    /** From the nearest one, every [widthM]. Those where nothing was heard are not there. */
    public fun bands(widthM: Double): List<RangeBand> {
        require(widthM > 0) { "A band has some width" }
        return heard
            .groupBy { (it.distanceM / widthM).toInt() }
            .toSortedMap()
            .map { (index, all) -> RangeBand(index * widthM, (index + 1) * widthM, all) }
    }
}

/** A position that the gateway heard from the collar itself. */
public data class HeardAt(
    public val time: Instant,
    public val collar: LatLonE7,
    public val user: LatLonE7,
    public val distanceM: Double,
    public val rssi: Int,
    public val snr: Float?,
    /** The same as in the signal meter: from 0, as weak as `search.signalWeakDbm`, to 1. */
    public val level: Float,
)

/** What was heard between two distances. */
public data class RangeBand(
    public val fromM: Double,
    public val untilM: Double,
    /** Never empty. */
    public val heard: List<HeardAt>,
) {
    /** The usual ones. One packet alone says little, because the signal changes a lot from one to the next one. */
    public val rssi: Double get() = heard.map { it.rssi.toDouble() }.middle()
    public val snr: Double? get() = heard.mapNotNull { it.snr?.toDouble() }.ifEmpty { null }?.middle()

    /** The median: the one in the middle, or the mean of both. */
    private fun List<Double>.middle(): Double = sorted().subList((size - 1) shr 1, (size shr 1) + 1).average()
}
