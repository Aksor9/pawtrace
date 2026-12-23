package org.pawtrace.core.common

import kotlin.time.Instant

/** Source of the current time. Nothing else may read the system clock (detekt rule `NoSystemTime`). */
public fun interface Clock {
    public fun now(): Instant
}
