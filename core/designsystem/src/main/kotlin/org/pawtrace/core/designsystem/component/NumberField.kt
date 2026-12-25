package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import org.pawtrace.core.designsystem.R

/** A number in a [range], which is always in sight. */
@Composable
fun NumberField(
    text: String,
    label: String,
    range: IntRange,
    isWrong: Boolean,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value = text,
    onValueChange = { onChange(it.trim()) },
    modifier = modifier,
    label = { Text(label) },
    supportingText = { Text(stringResource(R.string.number_range, range.first, range.last)) },
    isError = isWrong,
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
)
