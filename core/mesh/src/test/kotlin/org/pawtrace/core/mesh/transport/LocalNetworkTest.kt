package org.pawtrace.core.mesh.transport

import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.app.Activity
import android.app.Application
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.testing.fake.nodePins
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
class LocalNetworkTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val transports = Transports(app, Silent, Dispatchers.Unconfined, nodePins())
    private val target = GatewayTarget.Tcp("192.168.1.20", 4403)

    @Test
    @Config(sdk = [Build.VERSION_CODES.CINNAMON_BUN])
    fun `since Android 17 the user has to allow it`() =
        runTest {
            shadowOf(app).denyPermissions(ACCESS_LOCAL_NETWORK)
            val seen = mutableListOf<ConnectionFailure?>()
            backgroundScope.launch(Dispatchers.Unconfined) { transports.blocker(target).collect(seen::add) }
            assertEquals(ConnectionFailure.LOCAL_NETWORK_NOT_ALLOWED, seen.last())

            // The user allows it in the dialog of Android, and comes back.
            shadowOf(app).grantPermissions(ACCESS_LOCAL_NETWORK)
            Robolectric.buildActivity(Activity::class.java).setup()
            assertNull(seen.last())
        }

    @Test
    @Config(sdk = [Build.VERSION_CODES.BAKLAVA])
    fun `before Android 17 nobody has to allow it`() =
        runTest {
            shadowOf(app).denyPermissions(ACCESS_LOCAL_NETWORK)
            assertNull(transports.blocker(target).first())
        }

    private object Silent : Logger {
        override fun log(
            level: LogLevel,
            tag: String,
            message: String,
            throwable: Throwable?,
        ) = Unit
    }
}
