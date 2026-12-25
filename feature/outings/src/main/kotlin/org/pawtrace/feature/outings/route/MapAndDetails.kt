package org.pawtrace.feature.outings.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.pawtrace.core.designsystem.theme.Spacing

/**
 * The map stays while the [details] move below it, because they talk about it. If there is more room beside it, they
 * go there.
 *
 * @param map `null` if there is nothing to see on it.
 */
@Composable
internal fun MapAndDetails(
    map: (@Composable (Modifier) -> Unit)?,
    modifier: Modifier = Modifier,
    details: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(modifier) {
    if (map == null) {
        Details(Modifier.fillMaxSize(), details)
    } else if (maxWidth > maxHeight) {
        Row(Modifier.fillMaxSize()) {
            map(Modifier.weight(1f).fillMaxHeight())
            Details(Modifier.weight(1f).fillMaxHeight(), details)
        }
    } else {
        val height = maxHeight * MAP_PART
        Column(Modifier.fillMaxSize()) {
            map(Modifier.fillMaxWidth().height(height))
            Details(Modifier.fillMaxWidth().weight(1f), details)
        }
    }
}

@Composable
private fun Details(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
    Arrangement.spacedBy(Spacing.Medium),
    content = content,
)

private const val MAP_PART = 0.4f
