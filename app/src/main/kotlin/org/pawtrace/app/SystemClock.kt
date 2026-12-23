package org.pawtrace.app

import org.pawtrace.core.common.Clock
import javax.inject.Inject
import kotlin.time.Instant

/** The only code allowed to read the system clock. */
class SystemClock
    @Inject
    constructor() : Clock {
        override fun now(): Instant =
            kotlin.time.Clock.System
                .now()
    }
