package org.pawtrace.core.designsystem.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget

// The rows of a form.

@Composable
fun SectionTitle(
    @StringRes text: Int,
) = Text(
    stringResource(text),
    Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.Small).semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
)

/** One of several, and only one. */
@Composable
fun ChoiceRow(
    title: String,
    isChosen: Boolean,
    help: String? = null,
    onClick: () -> Unit,
) = OptionRow(Modifier.selectable(isChosen, role = Role.RadioButton, onClick = onClick)) {
    RadioButton(isChosen, onClick = null)
    Texts(title, help)
}

@Composable
fun CheckRow(
    title: String,
    isChecked: Boolean,
    onChange: (Boolean) -> Unit,
) = OptionRow(Modifier.toggleable(isChecked, role = Role.Checkbox, onValueChange = onChange)) {
    Checkbox(isChecked, onCheckedChange = null)
    Texts(title, help = null)
}

@Composable
fun SwitchRow(
    title: String,
    isOn: Boolean,
    help: String? = null,
    isEnabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) = OptionRow(Modifier.toggleable(isOn, isEnabled, Role.Switch, onValueChange = onChange)) {
    Texts(title, help, Modifier.weight(1f))
    Switch(isOn, onCheckedChange = null, enabled = isEnabled)
}

@Composable
private fun OptionRow(
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) = Row(
    modifier
        .fillMaxWidth()
        .heightIn(min = TouchTarget.Critical)
        .padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
    Arrangement.spacedBy(Spacing.Medium),
    Alignment.CenterVertically,
    content,
)

@Composable
private fun Texts(
    title: String,
    help: String?,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    Text(title)
    if (help != null) {
        Text(
            help,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
