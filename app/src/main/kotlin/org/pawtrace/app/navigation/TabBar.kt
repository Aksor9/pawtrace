package org.pawtrace.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density

/** The bottom bar (SDD §14.1). */
@Composable
internal fun TabBar(
    tabs: List<Tab>,
    isSelected: (Tab) -> Boolean,
    onSelect: (Tab) -> Unit,
) = NavigationBar {
    tabs.forEach { tab ->
        NavigationBarItem(
            selected = isSelected(tab),
            onClick = { onSelect(tab) },
            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
            label = { TabName(tab.title) },
        )
    }
}

/** The bar has a fixed height, so a name that grew as much as the rest of the text would be cut. */
@Composable
private fun TabName(
    @StringRes title: Int,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE)),
    ) {
        Text(stringResource(title), maxLines = 1)
    }
}

private const val MAX_FONT_SCALE = 1.3f
