package org.pawtrace.feature.share.hub

import androidx.annotation.StringRes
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
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.feature.share.R

/** Everything that goes out of the app or comes into it as a file or as a code (SDD §14.1). */
@Composable
fun ShareScreen(
    links: ShareLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.share_title), onBack = links.onBack)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        SectionTitle(R.string.share_with_others)
        Entry(R.string.share_group, R.string.share_group_summary, links.onShareGroup)
        Entry(R.string.join_group, R.string.join_group_summary, links.onJoinGroup)
        Entry(R.string.export_title, R.string.export_summary, links.onExport)
        SectionTitle(R.string.share_backups)
        Entry(R.string.backup_title, R.string.backup_summary, links.onBackUp)
        Entry(R.string.restore_title, R.string.restore_summary, links.onRestore)
    }
}

@Composable
private fun Entry(
    @StringRes title: Int,
    @StringRes summary: Int,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    supportingContent = { Text(stringResource(summary)) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(stringResource(title)) }
