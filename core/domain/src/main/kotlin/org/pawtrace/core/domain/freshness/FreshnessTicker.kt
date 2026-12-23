package org.pawtrace.core.domain.freshness

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.isActive
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Emits the current time now and at every `fresh.tickSec`, so that freshness is computed again even if
 * nothing arrives: silence is information too.
 */
public class FreshnessTicker(
    private val clock: Clock,
    settings: Flow<AppSettings>,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    public val ticks: Flow<Instant> =
        settings
            .map { it[Defaults.FRESH_TICK_SEC].seconds }
            .distinctUntilChanged()
            .transformLatest { interval ->
                while (currentCoroutineContext().isActive) {
                    emit(clock.now())
                    delay(interval)
                }
            }
}
