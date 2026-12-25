package org.pawtrace.core.location

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.Application
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.view.Surface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.model.Heading
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.HeadingSourceContract
import org.pawtrace.core.testing.contract.SensorBench
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.SensorBuilder
import org.robolectric.shadows.SensorEventBuilder
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

@RunWith(AndroidJUnit4::class)
class PhoneHeadingSourceTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val sensors = shadowOf(app.getSystemService(SensorManager::class.java))
    private val compass = sensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magnetometer = sensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val time = Instant.parse("2026-07-01T10:00:00Z")
    private val source = PhoneHeadingSource(app, PhoneLocationSource(app)::lastKnown, FakeClock(time))

    private val pyrenees = place(42.6955, 0.8520)
    private val queenstown = place(-45.03, 168.66)

    private fun sensor(type: Int) = SensorBuilder.newBuilder().setType(type).build()

    private fun place(
        latitude: Double,
        longitude: Double,
    ) = Location(LocationManager.GPS_PROVIDER).also {
        it.latitude = latitude
        it.longitude = longitude
        it.altitude = 1_500.0
        it.time = time.toEpochMilliseconds()
        it.elapsedRealtimeNanos = 1
    }

    @Before
    fun aPhoneWithCompass() {
        shadowOf(app).grantPermissions(ACCESS_FINE_LOCATION)
        sensors.addSensor(compass)
        sensors.addSensor(magnetometer)
    }

    private fun knownPlace(place: Location) =
        shadowOf(app.getSystemService(LocationManager::class.java)).simulateLocation(place)

    /** The flat phone turns [magneticDegrees] clockwise from the magnetic north. */
    private fun turnTo(
        magneticDegrees: Double,
        errorRad: Float = 0.1f,
    ) = sensors.sendSensorEventToListeners(event(magneticDegrees, errorRad))

    private fun event(
        magneticDegrees: Double,
        errorRad: Float,
    ): SensorEvent {
        val half = Math.toRadians(-magneticDegrees) / 2
        val vector = floatArrayOf(0f, 0f, sin(half).toFloat(), cos(half).toFloat(), errorRad)
        return SensorEventBuilder.newBuilder(compass, vector).build()
    }

    private fun accuracy(value: Int) =
        sensors.listeners.forEach { listener -> listener.onAccuracyChanged(magnetometer, value) }

    @Test
    fun `meets the contract`() {
        knownPlace(pyrenees)
        val bench =
            object : SensorBench<HeadingSource, Heading> {
                override val source = this@PhoneHeadingSourceTest.source
                override val isOn get() = sensors.listeners.isNotEmpty()

                override suspend fun deliver(value: Heading) =
                    turnTo(value.trueDegrees - declinationDegrees(pyrenees.toUserLocation(), time))
            }
        HeadingSourceContract.cases { bench }.forEach { it.run() }
    }

    /** Expected values of the World Magnetic Model 2025, calculated with pygeomag 1.1.0. */
    @Test
    fun `the declination is the one of the world magnetic model`() {
        assertEquals(1.8, declinationDegrees(pyrenees.toUserLocation(), time), 0.5)
        assertEquals(25.2, declinationDegrees(queenstown.toUserLocation(), time), 0.5)
    }

    @Test
    fun `the north is the true one`() =
        runTest {
            knownPlace(queenstown)
            source.headings.test {
                turnTo(0.0)
                assertEquals(25.0, awaitItem().trueDegrees)
                turnTo(-25.2)
                assertEquals(0.0, awaitItem().trueDegrees)
            }
        }

    /** Android writes the next reading in the same array. */
    @Test
    fun `a reading does not change while it waits`() =
        runTest {
            knownPlace(pyrenees)
            source.headings.test {
                val event = event(90.0, errorRad = 0.1f)
                sensors.sendSensorEventToListeners(event)
                event.values.fill(0f)
                assertEquals(Heading(92.0, needsCalibration = false), awaitItem())
            }
        }

    @Test
    fun `without a known place there is no true north yet`() =
        runTest {
            source.headings.test {
                turnTo(90.0)
                expectNoEvents()
                knownPlace(pyrenees)
                assertEquals(92.0, awaitItem().trueDegrees)
            }
        }

    @Test
    fun `it says that the compass needs calibration`() =
        runTest {
            knownPlace(pyrenees)
            source.headings.test {
                turnTo(90.0)
                assertFalse(awaitItem().needsCalibration)
                turnTo(90.0, errorRad = 1f)
                assertTrue(awaitItem().needsCalibration)
                accuracy(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
                turnTo(90.0)
                assertFalse(awaitItem().needsCalibration)
                accuracy(SensorManager.SENSOR_STATUS_UNRELIABLE)
                turnTo(90.0)
                assertTrue(awaitItem().needsCalibration)
            }
        }

    @Test
    fun `a phone without compass has no headings`() =
        runTest {
            sensors.removeSensor(compass)
            assertEquals(emptyList(), source.headings.toList())
        }

    @Test
    fun `it is the same flat, tilted or upright`() {
        // The top of the phone goes from the east to the sky, and the screen looks at the user.
        for (tilt in listOf(0.0, 45.0, 90.0, 120.0)) {
            val (cos, sin) = Math.toRadians(tilt).let { cos(it).toFloat() to sin(it).toFloat() }
            val matrix = floatArrayOf(0f, cos, -sin, -1f, 0f, 0f, 0f, sin, cos)
            assertEquals(90.0, headingDegrees(matrix, Surface.ROTATION_0), 1e-3, "$tilt°")
        }
    }

    @Test
    fun `it follows the screen when it turns`() {
        val topToTheNorth = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        val expected =
            mapOf(
                Surface.ROTATION_0 to 0.0,
                Surface.ROTATION_90 to 90.0,
                Surface.ROTATION_180 to 180.0,
                Surface.ROTATION_270 to 270.0,
            )
        assertEquals(expected, expected.mapValues { wholeDegrees(headingDegrees(topToTheNorth, it.key)) })
    }
}
