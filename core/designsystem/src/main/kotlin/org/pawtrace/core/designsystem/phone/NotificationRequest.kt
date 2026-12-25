package org.pawtrace.core.designsystem.phone

import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Asks for the notifications, if Android lets it, and goes on whatever the user answers. */
@Composable
fun rememberNotificationRequest(): (then: () -> Unit) -> Unit {
    val context = LocalContext.current
    var next by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permission =
        rememberLauncherForActivityResult(RequestPermission()) {
            next?.invoke()
            next = null
        }
    return { then ->
        if (context.canAskForNotifications()) {
            next = then
            permission.launch(POST_NOTIFICATIONS)
        } else {
            then()
        }
    }
}

/** With the permission, or before Android 13, only the settings can bring back what the user turned off. */
internal fun Context.canAskForNotifications() =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(POST_NOTIFICATIONS) != PERMISSION_GRANTED
