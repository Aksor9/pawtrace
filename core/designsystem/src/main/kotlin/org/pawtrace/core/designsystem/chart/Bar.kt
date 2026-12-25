package org.pawtrace.core.designsystem.chart

import androidx.compose.runtime.Immutable

@Immutable
data class Bar(
    val value: Double,
    /** Under it. Next to each other there is no room for all of them. */
    val label: String? = null,
)
