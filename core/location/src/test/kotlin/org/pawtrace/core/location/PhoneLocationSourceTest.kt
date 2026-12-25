package org.pawtrace.core.location

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.Application
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationPace
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.contract.LocationSourceContract
import org.pawtrace.core.testing.contract.SensorBench
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PhoneLocationSourceTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = shadowOf(app.getSystemService(LocationManager::class.java))

    @Before
    fun aPhoneInTheMountains() {
        shadowOf(app).grantPermissions(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
        manager.setProviderEnabled(LocationManager.FUSED_PROVIDER, true)
        manager.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    private inner class Bench(
        private val provider: String,
    ) : SensorBench<LocationSource, UserLocation> {
        override val source = PhoneLocationSource(app)
        override val isOn get() = manager.getLegacyLocationRequests(provider).isNotEmpty()

        override suspend fun deliver(value: UserLocation) = manager.simulateLocation(value.toAndroid(provider))
    }

    private fun UserLocation.toAndroid(provider: String) =
        Location(provider).also {
            it.latitude = position.latitude
            it.longitude = position.longitude
            it.time = time.toEpochMilliseconds()
            it.elapsedRealtimeNanos = 1
            accuracyM?.let { value -> it.accuracy = value.toFloat() }
            altitudeM?.let { value -> it.mslAltitudeMeters = value }
        }

    @Test
    fun `meets the contract`() {
        LocationSourceContract.cases { Bench(LocationManager.FUSED_PROVIDER) }.forEach { it.run() }
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R])
    fun `before Android 12 it uses the GPS`() =
        runTest {
            val bench = Bench(LocationManager.GPS_PROVIDER)
            backgroundScope.launch { bench.source.locations(LocationPace(5.seconds)).toList() }
            runCurrent()
            assertTrue(bench.isOn)
        }

    @Test
    fun `it asks for the GPS and for the pace of the use`() =
        runTest {
            backgroundScope.launch {
                PhoneLocationSource(app).locations(LocationPace(10.seconds, minDistanceM = 10)).toList()
            }
            runCurrent()
            val request = manager.getLocationRequests(LocationManager.FUSED_PROVIDER).single()
            assertEquals(LocationRequest.QUALITY_HIGH_ACCURACY, request.quality)
            assertEquals(10_000, request.intervalMillis)
            assertEquals(10f, request.minUpdateDistanceMeters)
        }

    @Test
    fun `without the precise permission it says so and turns nothing on`() =
        runTest {
            shadowOf(app).denyPermissions(ACCESS_FINE_LOCATION)
            val source = PhoneLocationSource(app)
            assertEquals(LocationAvailability.NO_PERMISSION, source.availability.first())
            assertEquals(emptyList(), source.locations(LocationPace(5.seconds)).toList())
            assertNull(source.lastKnown())
        }

    @Test
    fun `it notices that the user turns the location off`() =
        runTest {
            PhoneLocationSource(app).availability.test {
                assertEquals(LocationAvailability.AVAILABLE, awaitItem())
                manager.setProviderEnabled(LocationManager.FUSED_PROVIDER, false)
                app.sendBroadcast(Intent(LocationManager.PROVIDERS_CHANGED_ACTION))
                shadowOf(app.mainLooper).idle()
                assertEquals(LocationAvailability.TURNED_OFF, awaitItem())
            }
        }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `before Android 14 the GPS itself says where the sea level is`() =
        runTest {
            fun place(at: Duration) =
                Location(LocationManager.FUSED_PROVIDER).apply {
                    altitude = 1_764.1
                    accuracy = 5f
                    time = at.inWholeMilliseconds
                    elapsedRealtimeNanos = at.inWholeNanoseconds
                }
            PhoneLocationSource(app).locations(LocationPace(5.seconds)).test {
                manager.simulateLocation(place(at = 1.seconds))
                assertNull(awaitItem().altitudeM)
                manager.simulateNmeaMessage(
                    "\$GNGGA,101530.00,4236.0000,N,00001.2000,E,1,12,0.8,1712.4,M,51.7,M,,*5A",
                    0,
                )
                shadowOf(app.mainLooper).idle()
                manager.simulateLocation(place(at = 10.seconds))
                assertEquals(1_712.4, awaitItem().altitudeM!!, absoluteTolerance = 1e-6)
            }
        }

    @Test
    fun `an altitude above the ellipsoid is not used`() {
        val location = Location(LocationManager.GPS_PROVIDER).apply { altitude = 1_700.0 }
        assertNull(location.toUserLocation().altitudeM)
        location.mslAltitudeMeters = 1_650.0
        assertEquals(1_650.0, location.toUserLocation().altitudeM)
    }
}
