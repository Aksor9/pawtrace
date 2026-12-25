package org.pawtrace.app.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import org.pawtrace.app.R
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.TitleBar

/** The menu of what is prepared at home (SDD §14.1). */
@Composable
internal fun MoreScreen(onOpen: (MoreEntry) -> Unit) =
    Column {
        TitleBar(stringResource(R.string.tab_more))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            MoreEntry.entries.forEach { entry ->
                ListItem(
                    onClick = { onOpen(entry) },
                    supportingContent = { Text(stringResource(entry.summary)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                ) { Text(stringResource(entry.title)) }
            }
        }
    }
