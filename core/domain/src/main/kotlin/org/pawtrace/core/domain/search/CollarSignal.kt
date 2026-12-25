package org.pawtrace.core.domain.search

import org.pawtrace.core.domain.freshness.FreshnessThresholds
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Reception
import kotlin.time.Instant

/** How the gateway hears a collar, for the last metres of a search (RF-GUI-03). */
public sealed interface CollarSignal {
    /** Of its last packet with a position. */
    public val heardAt: Instant

    /** From the collar itself, so it grows on the way to it. */
    public data class Direct(
        override val heardAt: Instant,
        public val rssi: Int,
        public val snr: Float?,
        /** From 0, as weak as `search.signalWeakDbm`, to 1, as strong as `search.signalStrongDbm`. */
        public val level: Float,
        /** `null` until there are enough packets. */
        public val trend: SignalTrend? = null,
    ) : CollarSignal {
        /** The animal is probably so close that it can be heard or seen. */
        public val isStrong: Boolean get() = level == 1f
    }

    /** Another node repeated it, so its strength says how close is that node, and not the animal. */
    public data class Repeated(
        override val heardAt: Instant,
        public val hops: Int,
    ) : CollarSignal
}

public enum class SignalTrend { CLOSER, STEADY, FARTHER }

/**
 * @param fixes in any order, all of the same collar.
 * @return `null` if nothing is known about how it was heard.
 */
internal fun signalOf(
    fixes: List<PositionFix>,
    thresholds: FreshnessThresholds,
    settings: AppSettings,
): CollarSignal? {
    // The node database says how it was heard some other day.
    val heard = fixes.filter { it.source != PositionSource.NODEDB }.sortedByDescending { it.rxTime }
    val last = heard.firstOrNull()
    val hops = last?.reception?.hopsAway
    return when {
        last == null || hops == null -> null
        hops > 0 -> CollarSignal.Repeated(last.rxTime, hops)
        else -> directOf(last, heard.filter { last.rxTime - it.rxTime <= thresholds.lost }, settings)
    }
}

private fun directOf(
    last: PositionFix,
    heard: List<PositionFix>,
    settings: AppSettings,
): CollarSignal.Direct? {
    val rssi = last.reception.rssi ?: return null
    val strengths = heard.filter { it.reception.hopsAway == 0 }.mapNotNull { it.reception.strengthDbm }
    return CollarSignal.Direct(
        heardAt = last.rxTime,
        rssi = rssi,
        snr = last.reception.snr,
        level = levelOf(strengths.first(), settings),
        trend = trendOf(strengths, settings),
    )
}

/** The mean of the last packets against that of the ones before, because each packet alone changes a lot. */
private fun trendOf(
    strengths: List<Double>,
    settings: AppSettings,
): SignalTrend? {
    val count = settings[Defaults.SEARCH_SIGNAL_PACKETS]
    if (strengths.size < count + count) return null
    val change = strengths.take(count).average() - strengths.drop(count).take(count).average()
    val least = settings[Defaults.SEARCH_SIGNAL_TREND_DB]
    return when {
        change >= least -> SignalTrend.CLOSER
        change <= -least -> SignalTrend.FARTHER
        else -> SignalTrend.STEADY
    }
}

/** From 0, as weak as `search.signalWeakDbm`, to 1, as strong as `search.signalStrongDbm`. */
internal fun levelOf(
    strengthDbm: Double,
    settings: AppSettings,
): Float {
    val weak = settings[Defaults.SEARCH_SIGNAL_WEAK_DBM].toDouble()
    val strong = settings[Defaults.SEARCH_SIGNAL_STRONG_DBM].toDouble()
    return ((strengthDbm - weak) / (strong - weak)).coerceIn(0.0, 1.0).toFloat()
}

/** LoRa works below the noise. There, the RSSI is that of the noise, and the SNR says how much weaker the packet is. */
internal val Reception.strengthDbm: Double? get() = rssi?.let { it + minOf(snr ?: 0f, 0f).toDouble() }
