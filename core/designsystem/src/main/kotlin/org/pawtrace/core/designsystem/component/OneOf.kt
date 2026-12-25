package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget

/** One of a few options, all of them on the screen. With large letters they take more than one line. */
@Composable
fun <T> OneOf(
    options: List<T>,
    chosen: T,
    label: @Composable (T) -> String,
    onChoose: (T) -> Unit,
) = FlowRow(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(Spacing.Small)) {
    options.forEach { option ->
        val isChosen = option == chosen
        FilterChip(
            isChosen,
            onClick = { onChoose(option) },
            label = { Text(label(option)) },
            Modifier.heightIn(min = TouchTarget.Minimum).semantics { role = Role.RadioButton },
            // The colour alone does not say it.
            leadingIcon = if (isChosen) ({ Icon(painterResource(R.drawable.ic_check), null) }) else null,
        )
    }
}
