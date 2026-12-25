package org.pawtrace.feature.map

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.provider.Settings
import androidx.compose.material3.BottomSheetScaffoldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.format.message

/** Short messages about the location of the phone, with the way to solve them. */
internal class Messages(
    private val host: SnackbarHostState,
    private val context: Context,
    private val resources: Resources,
) {
    suspend fun locationIsOff() =
        show(
            R.string.location_is_off,
            R.string.location_turn_on,
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        )

    suspend fun locationIsDenied() =
        show(
            R.string.location_denied,
            R.string.location_settings,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )

    suspend fun locationIsUnknown() {
        host.showSnackbar(resources.getString(R.string.location_is_unknown))
    }

    suspend fun failed(error: AppError) {
        host.showSnackbar(resources.getString(error.message), withDismissAction = true)
    }

    private suspend fun show(
        text: Int,
        action: Int,
        solution: Intent,
    ) {
        val result = host.showSnackbar(resources.getString(text), resources.getString(action), withDismissAction = true)
        // Every phone has these two screens of the settings.
        if (result == SnackbarResult.ActionPerformed) context.startActivity(solution)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberMessages(sheet: BottomSheetScaffoldState): Messages {
    val context = LocalContext.current
    val resources = LocalResources.current
    return remember(sheet, context, resources) { Messages(sheet.snackbarHostState, context, resources) }
}
