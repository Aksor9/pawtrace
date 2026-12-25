package org.pawtrace.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** All digits have the same width, so that a number does not dance when it changes. */
private const val TABULAR_FIGURES = "tnum"

/**
 * The font of the phone: it has every alphabet that a name may need, and it respects what the user chose
 * in the system. Titles are heavier than those of Material, to be read at a glance.
 */
internal val PawTraceTypography =
    Typography().run {
        copy(
            displayLarge = displayLarge.tabular().copy(fontWeight = FontWeight.SemiBold),
            // For the age while the user walks: the smallest that the screen to navigate can have (SDD §14.4).
            displayMedium =
                displayMedium.tabular().copy(fontSize = 48.sp, lineHeight = 56.sp, fontWeight = FontWeight.SemiBold),
            headlineMedium = headlineMedium.tabular().copy(fontWeight = FontWeight.SemiBold),
            headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            titleLarge = titleLarge.tabular().copy(fontWeight = FontWeight.SemiBold),
            titleMedium = titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
            bodyLarge = bodyLarge.tabular(),
            bodyMedium = bodyMedium.tabular(),
            labelLarge = labelLarge.tabular().copy(fontWeight = FontWeight.SemiBold),
        )
    }

private fun TextStyle.tabular() = copy(fontFeatureSettings = TABULAR_FIGURES)
