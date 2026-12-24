package org.pawtrace.core.mapui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.model.OfflineRegion

/** Whom to thank for the maps on the screen: their licenses ask for it (RF-OFF-08). */
@Composable
fun MapAttribution(
    maps: List<OfflineRegion>,
    modifier: Modifier = Modifier,
) {
    val thanks = maps.map { it.look.attribution }.distinct()
    if (thanks.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    Text(
        text = thanks.joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onBackground,
        modifier =
            modifier
                .background(colors.background.copy(alpha = BACKGROUND_ALPHA), MaterialTheme.shapes.extraSmall)
                .padding(horizontal = Spacing.XSmall),
    )
}

private const val BACKGROUND_ALPHA = 0.7f
