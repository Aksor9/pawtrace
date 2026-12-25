package org.pawtrace.core.designsystem.phone

import android.Manifest
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.Manifest.permission.POST_NOTIFICATIONS
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.pawtrace.core.common.SuggestedAction

/**
 * Takes the user to what Android lets them change, and then does what they wanted at first. The explanation
 * is already on the screen: it is the message of the error.
 */
@Composable
fun rememberPhoneSettings(): (action: SuggestedAction, then: () -> Unit) -> Unit {
    val activity = LocalActivity.current
    val context = LocalContext.current
    var next by remember { mutableStateOf<(() -> Unit)?>(null) }
    val goOn = {
        next?.invoke()
        next = null
    }
    val settings = rememberLauncherForActivityResult(StartActivityForResult()) { goOn() }
    val permissions =
        rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
            val denied = answers.filterValues { !it }.keys
            // Android does not ask again after two refusals. Then the settings of the app are the only way.
            val isForGood =
                denied.isNotEmpty() && denied.none { activity?.shouldShowRequestPermissionRationale(it) == true }
            if (isForGood) settings.launch(context.settingsOf(denied)) else goOn()
        }
    return { action, then ->
        next = then
        when (action) {
            SuggestedAction.ALLOW_BLUETOOTH -> {
                permissions.launch(BLUETOOTH)
            }

            SuggestedAction.ALLOW_LOCATION -> {
                permissions.launch(LOCATION)
            }

            SuggestedAction.ALLOW_LOCAL_NETWORK -> {
                permissions.launch(LOCAL_NETWORK)
            }

            SuggestedAction.ALLOW_NOTIFICATIONS -> {
                if (context.canAskForNotifications()) {
                    permissions.launch(NOTIFICATIONS)
                } else {
                    settings.launch(context.notificationSettings())
                }
            }

            SuggestedAction.ALLOW_CAMERA -> {
                permissions.launch(CAMERA)
            }

            SuggestedAction.TURN_ON_BLUETOOTH -> {
                settings.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }

            SuggestedAction.TURN_ON_LOCATION -> {
                settings.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }

            SuggestedAction.OPEN_BLUETOOTH_SETTINGS -> {
                settings.launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }

            else -> {
                goOn()
            }
        }
    }
}

/** Where the user can change their mind about the [denied] permissions. */
private fun Context.settingsOf(denied: Set<String>) =
    if (POST_NOTIFICATIONS in denied) {
        notificationSettings()
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    }

private fun Context.notificationSettings() =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)

private val BLUETOOTH = arrayOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT)

private val CAMERA = arrayOf(Manifest.permission.CAMERA)

private val NOTIFICATIONS = arrayOf(POST_NOTIFICATIONS)

/** Only Android 17 and later say that it is missing. */
@SuppressLint("InlinedApi")
private val LOCAL_NETWORK = arrayOf(ACCESS_LOCAL_NETWORK)

/** Android 12 and later ask for both together. This is for the earlier ones, but it does no harm. */
private val LOCATION = arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
