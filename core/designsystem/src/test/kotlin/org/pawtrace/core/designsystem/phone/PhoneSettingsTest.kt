package org.pawtrace.core.designsystem.phone

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.Manifest.permission.CAMERA
import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.testing.FakeAndroid
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class PhoneSettingsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var retries = 0
    private val android = FakeAndroid()
    private lateinit var solve: (SuggestedAction, () -> Unit) -> Unit
    private lateinit var askForNotifications: (() -> Unit) -> Unit

    @Before
    fun setUp() =
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
                solve = rememberPhoneSettings()
                askForNotifications = rememberNotificationRequest()
            }
        }

    private fun solve(action: SuggestedAction) = compose.runOnIdle { solve(action) { retries++ } }

    private fun allowNotifications() =
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(POST_NOTIFICATIONS)

    @Test
    fun `each permission is asked for, and then it does what the user wanted`() {
        val permissions =
            mapOf(
                SuggestedAction.ALLOW_BLUETOOTH to setOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT),
                SuggestedAction.ALLOW_LOCATION to setOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION),
                SuggestedAction.ALLOW_LOCAL_NETWORK to setOf(ACCESS_LOCAL_NETWORK),
                SuggestedAction.ALLOW_NOTIFICATIONS to setOf(POST_NOTIFICATIONS),
                SuggestedAction.ALLOW_CAMERA to setOf(CAMERA),
            )
        for ((action, expected) in permissions) {
            solve(action)
            assertEquals(expected, android.asked.last())
        }
        assertEquals(permissions.size, retries)
    }

    @Test
    fun `when Android does not ask any more, it opens the settings of the app`() {
        android.allows = false
        solve(SuggestedAction.ALLOW_BLUETOOTH)
        assertEquals(listOf(Settings.ACTION_APPLICATION_DETAILS_SETTINGS), android.opened)
        // Back from the settings, it tries again, and the screen says if it is still missing.
        assertEquals(1, retries)
    }

    @Test
    fun `the notifications have their own settings, which are the only way once they are allowed`() {
        android.allows = false
        solve(SuggestedAction.ALLOW_NOTIFICATIONS)
        assertEquals(listOf(Settings.ACTION_APP_NOTIFICATION_SETTINGS), android.opened)

        allowNotifications()
        solve(SuggestedAction.ALLOW_NOTIFICATIONS)
        assertEquals(1, android.asked.size)
        assertEquals(List(2) { Settings.ACTION_APP_NOTIFICATION_SETTINGS }, android.opened)
        assertEquals(2, retries)
    }

    @Test
    fun `what comes after asking for the notifications does not depend on the answer`() {
        android.allows = false
        compose.runOnIdle { askForNotifications { retries++ } }
        assertEquals(listOf(setOf(POST_NOTIFICATIONS)), android.asked)
        assertEquals(emptyList<String>(), android.opened)
        assertEquals(1, retries)

        allowNotifications()
        compose.runOnIdle { askForNotifications { retries++ } }
        assertEquals(1, android.asked.size)
        assertEquals(2, retries)
    }

    @Test
    fun `after a first refusal it only explains again`() {
        android.allows = false
        shadowOf(compose.activity.packageManager).setShouldShowRequestPermissionRationale(BLUETOOTH_SCAN, true)
        solve(SuggestedAction.ALLOW_BLUETOOTH)
        assertEquals(emptyList<String>(), android.opened)
        assertEquals(1, retries)
    }

    @Test
    fun `what is turned off is turned on in the settings of the phone`() {
        val screens =
            mapOf(
                SuggestedAction.TURN_ON_BLUETOOTH to BluetoothAdapter.ACTION_REQUEST_ENABLE,
                SuggestedAction.TURN_ON_LOCATION to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
                SuggestedAction.OPEN_BLUETOOTH_SETTINGS to Settings.ACTION_BLUETOOTH_SETTINGS,
            )
        screens.keys.forEach(::solve)
        assertEquals(screens.values.toList(), android.opened)
        assertEquals(screens.size, retries)
    }

    @Test
    fun `to try again it needs nothing from the phone`() {
        solve(SuggestedAction.RETRY)
        assertEquals(1, retries)
        assertEquals(emptyList<String>(), android.opened)
    }
}
