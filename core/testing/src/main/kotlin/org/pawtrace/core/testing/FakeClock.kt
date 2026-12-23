package org.pawtrace.core.testing

import org.pawtrace.core.common.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** A clock that moves only when a test says so. */
public class FakeClock(
    private var current: Instant = Instant.parse("2026-01-01T10:00:00Z"),
) : Clock {
    override fun now(): Instant = current

    public fun advanceBy(duration: Duration) {
        current += duration
    }

    public fun setTo(instant: Instant) {
        current = instant
    }
}
