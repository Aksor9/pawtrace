package org.pawtrace.feature.settings

import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Something that opens another screen. */
@Composable
internal fun LinkRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    supportingContent = { Text(summary) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(title) }
