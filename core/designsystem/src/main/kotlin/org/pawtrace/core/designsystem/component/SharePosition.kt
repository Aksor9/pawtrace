package org.pawtrace.core.designsystem.component

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.sharePosition
import org.pawtrace.core.model.PositionFix

/** For the title bar of a screen about one animal (RF-GUI-05). */
@Composable
fun SharePosition(
    name: String,
    fix: PositionFix,
) {
    val context = LocalContext.current
    IconButton({ context.sharePosition(name, fix) }) {
        Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share_position))
    }
}
