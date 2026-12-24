package org.pawtrace.feature.gateways

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.model.GatewayId
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class PhoneSettingsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<GatewaysUiEvent>()
    private val retry = GatewaysUiEvent.ConnectClicked(GatewayId("pocket"))
    private val android = FakeAndroid()
    private lateinit var solve: (SuggestedAction, GatewaysUiEvent) -> Unit

    @Before
    fun setUp() =
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
                solve = rememberPhoneSettings(events::add)
            }
        }

    private fun solve(action: SuggestedAction) = compose.runOnIdle { solve(action, retry) }

    @Test
    fun `each permission is asked for, and then it does what the user wanted`() {
        val permissions =
            mapOf(
                SuggestedAction.ALLOW_BLUETOOTH to setOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT),
                SuggestedAction.ALLOW_LOCATION to setOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION),
                SuggestedAction.ALLOW_LOCAL_NETWORK to setOf(ACCESS_LOCAL_NETWORK),
            )
        for ((action, expected) in permissions) {
            solve(action)
            assertEquals(expected, android.asked.last())
            assertEquals(retry, events.last())
        }
        assertEquals(permissions.size, events.size)
    }

    @Test
    fun `when Android does not ask any more, it opens the settings of the app`() {
        android.allows = false
        solve(SuggestedAction.ALLOW_BLUETOOTH)
        assertEquals(listOf(Settings.ACTION_APPLICATION_DETAILS_SETTINGS), android.opened)
        // Back from the settings, it tries again, and the screen says if it is still missing.
        assertEquals(listOf<GatewaysUiEvent>(retry), events)
    }

    @Test
    fun `after a first refusal it only explains again`() {
        android.allows = false
        shadowOf(compose.activity.packageManager).setShouldShowRequestPermissionRationale(BLUETOOTH_SCAN, true)
        solve(SuggestedAction.ALLOW_BLUETOOTH)
        assertEquals(emptyList<String>(), android.opened)
        assertEquals(listOf<GatewaysUiEvent>(retry), events)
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
        assertEquals(screens.size, events.size)
    }

    @Test
    fun `to try again it needs nothing from the phone`() {
        solve(SuggestedAction.RETRY)
        assertEquals(listOf<GatewaysUiEvent>(retry), events)
        assertEquals(emptyList<String>(), android.opened)
    }

    /** Answers at once. */
    private class FakeAndroid : ActivityResultRegistryOwner {
        var allows = true
        val asked = mutableListOf<Set<String>>()
        val opened = mutableListOf<String>()

        override val activityResultRegistry =
            object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    if (input is Intent) {
                        opened += input.action.orEmpty()
                        dispatchResult(requestCode, ActivityResult(Activity.RESULT_OK, null))
                    } else {
                        val permissions = (input as Array<*>).filterIsInstance<String>().toSet()
                        asked += permissions
                        dispatchResult(requestCode, permissions.associateWith { allows })
                    }
                }
            }
    }
}
