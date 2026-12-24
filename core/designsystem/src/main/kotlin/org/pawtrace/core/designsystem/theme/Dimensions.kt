package org.pawtrace.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object Spacing {
    val XSmall = 4.dp
    val Small = 8.dp
    val Medium = 16.dp
    val Large = 24.dp
    val XLarge = 32.dp
}

/** Sizes that a gloved finger can hit (RNF-A11Y-02). */
object TouchTarget {
    val Minimum = 48.dp
    val Critical = 56.dp
}

/** Lines that separate things. They are thicker in the high contrast theme. */
@Immutable
data class Borders(
    val normal: Dp = 1.dp,
    /** Around surfaces that other themes tell apart by their colour alone. */
    val surface: Dp = 0.dp,
)
