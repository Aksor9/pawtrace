package org.pawtrace.core.common.codec

import org.pawtrace.core.common.megabytes

/** How big a document can be, in bytes and without compression, so that nobody fills the memory with one. */
public object DocumentLimits {
    /** The biggest group takes much less. */
    public val group: Int = 1.megabytes.toInt()

    /** Some zones have tens of thousands of corners. */
    public val backup: Int = 32.megabytes.toInt()
}
