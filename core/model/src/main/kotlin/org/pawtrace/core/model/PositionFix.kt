package org.pawtrace.core.model

import kotlin.time.Instant

/** Where a position comes from (REV-04). */
public enum class PositionSource {
    /** A position packet heard by radio. */
    RADIO,

    /** The node database that the gateway sends in the handshake: always old. */
    NODEDB,

    /** The mesh simulator. */
    SIMULATED,
}

/** Channel on which a packet arrived. The index is local to a gateway; the hash identifies the channel. */
public data class ChannelRef(
    public val index: Int,
    public val hash: Int? = null,
) {
    init {
        require(index >= 0) { "Negative channel index" }
    }
}

/** Radio conditions of a reception, for the signal meter. */
public data class Reception(
    public val snr: Float? = null,
    public val rssi: Int? = null,
    public val hopsAway: Int? = null,
)

/**
 * A position of a node.
 *
 * Altitude, DOP and satellites arrive only if the tracker is configured to send them, so they are
 * optional everywhere (REV-02).
 */
public data class PositionFix(
    public val nodeNum: NodeNum,
    public val position: LatLonE7,
    /** When the GPS computed the position. */
    public val fixTime: Instant,
    /** When the app received it. */
    public val rxTime: Instant,
    public val source: PositionSource,
    /** The packet had no trustworthy time, so [fixTime] is not reliable. */
    public val timeApproximate: Boolean = false,
    public val subjectId: SubjectId? = null,
    public val outingId: OutingId? = null,
    public val altitudeM: Int? = null,
    /** Position dilution of precision, as a plain ratio (the protocol sends hundredths). */
    public val pdop: Double? = null,
    public val satellitesInView: Int? = null,
    /** Bits kept by the privacy truncation of the channel. It says nothing about the GPS error (REV-01). */
    public val precisionBits: Int? = null,
    public val reception: Reception = Reception(),
    public val channel: ChannelRef? = null,
    public val packetId: Long? = null,
    public val gatewayId: GatewayId? = null,
) {
    init {
        require(pdop == null || pdop > 0.0) { "DOP must be positive" }
        require(precisionBits == null || precisionBits in PRECISION_BITS) { "Precision bits out of range" }
        require(satellitesInView == null || satellitesInView >= 0) { "Negative satellites" }
        // Reception time would make an old position of the node database look fresh.
        require(source != PositionSource.NODEDB || !timeApproximate) { "A node database position needs a fix time" }
    }

    /** The instant from which the age of this position counts. */
    public val ageReference: Instant
        get() = if (timeApproximate) rxTime else fixTime

    private companion object {
        val PRECISION_BITS = 1..32
    }
}
