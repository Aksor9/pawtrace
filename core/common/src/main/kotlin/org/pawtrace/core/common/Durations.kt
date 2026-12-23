package org.pawtrace.core.common

import kotlin.time.Duration

/** The middle value, or the mean of the two middle ones. `null` if there are none. */
public fun Collection<Duration>.median(): Duration? {
    if (isEmpty()) return null
    val sorted = sorted()
    return (sorted[(size - 1) / 2] + sorted[size / 2]) / 2
}
