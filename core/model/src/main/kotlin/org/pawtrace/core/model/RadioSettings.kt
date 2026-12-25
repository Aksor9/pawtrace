package org.pawtrace.core.model

import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** How the nodes of a mesh talk with LoRa. All of them do it in the same way, or they do not hear each other. */
public data class RadioSettings(
    public val bandwidthKhz: Double,
    /** From 5 to 12: each one more almost halves the speed. */
    public val spreadingFactor: Int,
    /** The second number of the coding rate: 5 for 4/5, and up to 8 for 4/8. */
    public val codingRate: Int,
    /** How much of the time the law of the region lets a node talk, from 0 to 1, or `null` if there is no limit. */
    public val dutyCycle: Double? = null,
) {
    /**
     * For how long a packet of [bytes] takes the radio channel, with an explicit header and CRC, as Meshtastic
     * sends them. It is the formula of the application note AN1200.13 of Semtech, who makes the chips.
     */
    public fun airtimeOf(
        bytes: Int,
        preambleSymbols: Int,
    ): Duration {
        val symbolMs = (1 shl spreadingFactor) / bandwidthKhz
        // Slow symbols carry two bits less, because the clocks of both nodes can move apart.
        val bitsPerSymbol = if (symbolMs >= SLOW_SYMBOL_MS) spreadingFactor - 2 else spreadingFactor
        val bits = bytes * Byte.SIZE_BITS + CRC_AND_HEADER_BITS - 4 * spreadingFactor
        val blocks = ceil(bits.coerceAtLeast(0) / (4.0 * bitsPerSymbol))
        return ((preambleSymbols + FIXED_SYMBOLS + blocks * codingRate) * symbolMs).milliseconds
    }

    private companion object {
        const val SLOW_SYMBOL_MS = 16.0
        const val CRC_AND_HEADER_BITS = 44

        /** The end of the preamble and the first block. */
        const val FIXED_SYMBOLS = 12.25
    }
}
