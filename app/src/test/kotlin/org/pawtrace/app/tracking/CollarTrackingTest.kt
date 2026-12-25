package org.pawtrace.app.tracking

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.location.LocationManager
import android.os.Build
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.testing.TestLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.DefaultDispatcherProvider
import org.pawtrace.app.SystemClock
import org.pawtrace.app.world.CollarWorld
import org.pawtrace.app.world.NodeSecrets
import org.pawtrace.app.world.SimulatedWorld
import org.pawtrace.app.world.Stage
import org.pawtrace.app.world.Worlds
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.notifications.TrackingNotifications
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Without a node that answers: what matters here is what the app asks from Android. */
@RunWith(AndroidJUnit4::class)
class CollarTrackingTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val app = shadowOf(context)
    private val settings: SettingsRepository = InMemorySettingsRepository()
    private val clock = SystemClock()
    private val dispatchers = DefaultDispatcherProvider()
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
    private val logger = MaskingLogger(SecretMasker()) {}
    private val collars =
        CollarWorld(
            context,
            dispatchers,
            clock,
            settings,
            logger,
            PawTraceStorage.open(context, dispatchers.io),
            NodeSecrets(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value),
            scope,
        )
    private val worlds =
        Worlds(settings, { collars }, SimulatedWorld(context, settings, clock, dispatchers, logger, scope), scope)
    private val process = TestLifecycleOwner(Lifecycle.State.CREATED, Dispatchers.Unconfined)
    private val tracking =
        CollarTracking(
            context,
            worlds,
            settings,
            clock,
            TrackingNotifications(context),
            AppVisibility(process.lifecycle),
            logger,
            scope,
        )
    private val outings = collars.world.storage.outings
    private val outing = Outing(OutingId("today"), "Ridge", clock.now() - 10.minutes)

    @Before
    fun setUp() = app.grantPermissions(BLUETOOTH_CONNECT, ACCESS_FINE_LOCATION, ACCESS_LOCAL_NETWORK)

    @After
    fun tearDown() = scope.cancel()

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30.seconds) { block() } }

    private suspend fun enter(source: AnimalSource) {
        settings.set(Defaults.DEMO_ANIMAL_SOURCE, source)
        val isSimulated = source == AnimalSource.SIMULATOR
        worlds.stage.first { it is Stage.Inside && it.world.isSimulated == isSimulated }
    }

    /** A port where nobody listens. */
    private suspend fun saveGateway() =
        collars.world.storage.gateways.save(
            Gateway(GatewayId("pocket"), "Pocket", GatewayTarget.Tcp("127.0.0.1", 1), isDefault = true),
        )

    private suspend fun eventually(
        what: String,
        condition: () -> Boolean,
    ) = try {
        withTimeout(10.seconds) { while (!condition()) delay(10.milliseconds) }
    } catch (e: TimeoutCancellationException) {
        throw AssertionError("It never happened: $what", e)
    }

    private suspend fun startedService(): String? {
        eventually("the service starts") { app.peekNextStartedService() != null }
        return app.nextStartedService.component?.className
    }

    private fun ShadowApplication.clearStoppedServices() {
        do {
            val stopped = nextStoppedService
        } while (stopped != null)
    }

    private val warnings
        get() =
            shadowOf(context.getSystemService(NotificationManager::class.java))
                .allNotifications
                .map { it.extras.getString(Notification.EXTRA_TITLE) }

    @Test
    fun `an outing starts the service when the app is on screen, and its end stops it`() =
        test {
            saveGateway()
            enter(AnimalSource.COLLARS)
            tracking.start()
            process.currentState = Lifecycle.State.RESUMED
            eventually("the connection starts") { collars.world.gateway.connectionState.value != ConnectionState.Idle }
            assertNull(app.peekNextStartedService())
            outings.start(outing)
            assertEquals(MeshForegroundService::class.java.name, startedService())
            // Coming back to the app starts it again, to use the location too.
            eventually("it starts again") {
                val isVisible = process.currentState == Lifecycle.State.RESUMED
                process.currentState = if (isVisible) Lifecycle.State.CREATED else Lifecycle.State.RESUMED
                app.nextStartedService != null
            }
            app.clearStoppedServices()
            outings.finish(outing.id, clock.now())
            eventually("the service stops") { app.nextStoppedService != null }
        }

    @Test
    fun `the demo and the first screen need no service`() =
        test {
            tracking.start()
            process.currentState = Lifecycle.State.RESUMED
            enter(AnimalSource.SIMULATOR)
            tracking.resume()
            assertNull(app.peekNextStartedService())
            assertEquals(emptyList(), warnings)
        }

    @Test
    fun `an update in the middle of an outing starts the service again`() =
        test {
            saveGateway()
            outings.start(outing)
            enter(AnimalSource.COLLARS)
            tracking.resume()
            assertEquals(MeshForegroundService::class.java.name, startedService())
            assertEquals(emptyList(), warnings)
        }

    @Test
    fun `an update without an outing starts nothing`() =
        test {
            saveGateway()
            enter(AnimalSource.COLLARS)
            tracking.resume()
            assertNull(app.peekNextStartedService())
            assertEquals(emptyList(), warnings)
        }

    @Test
    fun `without permission for the service it asks the user, and does not go on alone`() =
        test {
            app.denyPermissions(BLUETOOTH_CONNECT)
            saveGateway()
            outings.start(outing)
            enter(AnimalSource.COLLARS)
            tracking.start()
            tracking.resume()
            assertEquals(listOf("The outing is not being tracked"), warnings.map { it.toString() })
            assertNull(app.peekNextStartedService())
            eventually("it disconnects") { collars.world.gateway.connectionState.value == ConnectionState.Idle }
            // Once the service works, there is nothing to warn about.
            tracking.onServiceStarted()
            assertEquals(emptyList(), warnings)
            eventually("it connects") { collars.world.gateway.connectionState.value != ConnectionState.Idle }
        }

    @Test
    fun `the summary follows the connection and the animals`() =
        test {
            enter(AnimalSource.COLLARS)
            assertIs<ConnectionState.Idle>(tracking.summary.first().connection)
            saveGateway()
            tracking.start()
            process.currentState = Lifecycle.State.RESUMED
            assertIs<ConnectionState.Active>(
                tracking.summary.first { it.connection is ConnectionState.Active }.connection,
            )
        }

    @Test
    fun `the types of the service are only those that Android allows now`() {
        val device = 0x10
        val location = 0x08
        shadowOf(context.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
        assertEquals(device or location, context.serviceTypes(isVisible = true))
        assertEquals(device, context.serviceTypes(isVisible = false))
        shadowOf(context.getSystemService(LocationManager::class.java)).setLocationEnabled(false)
        assertEquals(device, context.serviceTypes(isVisible = true))
        app.denyPermissions(BLUETOOTH_CONNECT, ACCESS_FINE_LOCATION)
        assertEquals(0, context.serviceTypes(isVisible = true))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R])
    fun `before Android 14 the types need nothing`() {
        app.denyPermissions(BLUETOOTH_CONNECT, ACCESS_FINE_LOCATION)
        assertEquals(0x18, context.serviceTypes(isVisible = false))
        assertNull(context.lastExit())
    }
}
