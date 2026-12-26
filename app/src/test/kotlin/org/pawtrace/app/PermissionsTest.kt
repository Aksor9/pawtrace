package org.pawtrace.app

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

/**
 * A library can add a permission, or open a door to the other apps, without anyone noticing: every new permission has
 * to be in SDD §15.1 and here.
 */
@RunWith(AndroidJUnit4::class)
class PermissionsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val expected =
        setOf(
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_LOCAL_NETWORK",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.BLUETOOTH_SCAN",
            "android.permission.CAMERA",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
            "android.permission.FOREGROUND_SERVICE_LOCATION",
            "android.permission.INTERNET",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "android.permission.USE_FULL_SCREEN_INTENT",
            // Of the app itself, for its own broadcasts.
            "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )

    /** Only the debug build has them: they come with the previews and the tests of Compose. */
    private val toolsOfDebug =
        setOf("androidx.compose.ui.tooling.PreviewActivity", "androidx.activity.ComponentActivity")

    @Test
    fun `the app only asks for what the design allows`() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertEquals(expected, info.requestedPermissions.orEmpty().toSet())
    }

    /** Those with a permission are only for the system, which is who has it. */
    @Test
    fun `the other apps can only open the first screen`() {
        val flags =
            PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or
                PackageManager.GET_PROVIDERS
        val info = context.packageManager.getPackageInfo(context.packageName, flags)
        val open =
            info.activities.orEmpty().filter { it.exported && it.permission == null } +
                info.services.orEmpty().filter { it.exported && it.permission == null } +
                info.receivers.orEmpty().filter { it.exported && it.permission == null } +
                info.providers.orEmpty().filter { it.exported && it.readPermission == null }
        assertEquals(listOf(MainActivity::class.java.name), open.map { it.name } - toolsOfDebug)
    }
}
