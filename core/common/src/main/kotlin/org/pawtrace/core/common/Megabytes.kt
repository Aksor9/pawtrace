package org.pawtrace.core.common

private const val BYTES_PER_MEGABYTE = 1L shl 20

/** So many megabytes, in bytes. */
public val Int.megabytes: Long
    get() = this * BYTES_PER_MEGABYTE
