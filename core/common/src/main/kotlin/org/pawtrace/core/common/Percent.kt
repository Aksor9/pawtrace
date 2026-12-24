package org.pawtrace.core.common

private const val WHOLE = 100

/** This percentage of [value]: 10 of 300 is 30. */
public fun Int.percentOf(value: Double): Double = value * this / WHOLE
