package org.pawtrace.core.designsystem.phone

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Asks for the lock of the phone, so that nobody else sees a secret while the phone is unlocked (SDD §15.2).
 *
 * @param onNoLock the phone has no lock, so there is no way to know who holds it.
 */
@Composable
fun rememberOwnerCheck(
    onConfirmed: () -> Unit,
    onNoLock: () -> Unit,
): (reason: String) -> Unit {
    val context = LocalContext.current
    val check =
        rememberLauncherForActivityResult(StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) onConfirmed()
        }
    return { reason ->
        val question = context.lockQuestion(reason)
        if (question == null) onNoLock() else check.launch(question)
    }
}

/**
 * Android recommends the dialog of the fingerprint instead, but it needs one permission more, and this screen
 * also accepts the fingerprint in the phones that have it.
 */
@Suppress("DEPRECATION")
private fun Context.lockQuestion(reason: String): Intent? =
    getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(null, reason)

/** While it is on the screen, nobody can take a picture of it, and the list of recent apps does not show it. */
@Composable
fun NoScreenshots() {
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        window?.addFlags(FLAG_SECURE)
        onDispose { window?.clearFlags(FLAG_SECURE) }
    }
}
