package org.pawtrace.feature.outings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.theme.Spacing

@Composable
internal fun SectionTitle(
    @StringRes text: Int,
) = Text(
    stringResource(text),
    Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.Small).semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
)
