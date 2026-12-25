package org.pawtrace.feature.map.animal

import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.pawtrace.core.designsystem.format.text
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.CoordinateFormat
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.feature.map.R

/** The place itself, for a paper map or for another app (RF-MAP-09). */
@Composable
internal fun Coordinates(
    position: LatLonE7,
    format: CoordinateFormat,
) = Row(
    Modifier.fillMaxWidth(),
    Arrangement.spacedBy(Spacing.Medium),
    Alignment.CenterVertically,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val name = stringResource(R.string.coordinates)
    val text = position.text(format)
    val context = LocalContext.current
    val copied = stringResource(R.string.coordinates_copied)
    Text(text, Modifier.weight(1f))
    TextButton(
        {
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(name, text)))
                // The later ones already say it.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                }
            }
        },
        Modifier.heightIn(min = TouchTarget.Minimum),
    ) { Text(stringResource(R.string.coordinates_copy)) }
}
