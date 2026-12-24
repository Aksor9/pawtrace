package org.pawtrace.core.domain.mesh

import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import kotlin.math.pow
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * How long to wait before trying to connect again, after [failures] attempts that failed (RF-CON-06). Each
 * wait is longer than the last one, up to a maximum. The jitter keeps several phones that lost the same
 * gateway from trying at the same time.
 */
public fun AppSettings.reconnectDelay(
    failures: Int,
    random: Random = Random,
): Duration {
    val first = this[Defaults.CONN_RECONNECT_MIN_DELAY_MS].toDouble()
    val longest = this[Defaults.CONN_RECONNECT_MAX_DELAY_MS].toDouble()
    val growing = first * this[Defaults.CONN_RECONNECT_FACTOR].pow(failures - 1)
    val spread = this[Defaults.CONN_RECONNECT_JITTER]
    val jitter = if (spread > 0) random.nextDouble(-spread, spread) else 0.0
    return (growing.coerceAtMost(longest) * (1 + jitter)).coerceAtMost(longest).milliseconds
}
