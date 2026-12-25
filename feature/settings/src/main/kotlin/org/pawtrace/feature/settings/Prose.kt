package org.pawtrace.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.Spacing

// The screens that are mostly to read.

@Composable
internal fun Heading(
    @StringRes text: Int,
) = Text(
    stringResource(text),
    Modifier.semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
)

/** One of a list. */
@Composable
internal fun Point(text: String) =
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        // As high as the first line, also with a large font.
        val line = with(LocalDensity.current) { LocalTextStyle.current.lineHeight.toDp() }
        Box(Modifier.size(width = BULLET, height = line), Alignment.Center) {
            Box(Modifier.size(BULLET).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
        Text(text)
    }

private val BULLET = 6.dp
