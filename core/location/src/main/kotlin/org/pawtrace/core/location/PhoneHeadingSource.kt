package org.pawtrace.core.location

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.UserLocation
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Compass with the rotation vector of Android, which already joins the magnetometer, the accelerometer
 * and the gyroscope. It turns the magnetic north into the true one with the model of the magnetic field
 * that Android carries (REV-08), so it emits nothing until the phone knows a place.
 *
 * @param lastPlace where the user is, more or less. It must not turn on the GPS.
 */
public class PhoneHeadingSource(
    context: Context,
    private val lastPlace: () -> UserLocation?,
    private val clock: Clock,
) : HeadingSource {
    private val sensors = checkNotNull(context.getSystemService(SensorManager::class.java))
    private val displays = checkNotNull(context.getSystemService(DisplayManager::class.java))

    override val headings: Flow<Heading>
        get() {
            // The second one is for phones without a gyroscope.
            val compass =
                sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                    ?: sensors.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
                    ?: return emptyFlow()
            return combine(magneticHeadings(compass), declinations()) { magnetic, declination ->
                Heading(wholeDegrees(magnetic.degrees + declination), magnetic.needsCalibration)
            }.distinctUntilChanged().conflate()
        }

    /**
     * The sensor speaks many times a second. Who listens to it works out only the last reading, at its own pace:
     * a slow phone would otherwise spend all its time on old ones, with the screen waiting.
     */
    private fun magneticHeadings(compass: Sensor): Flow<MagneticHeading> {
        val matrix = FloatArray(MATRIX_SIZE)
        val display = displays.getDisplay(Display.DEFAULT_DISPLAY)
        return readings(compass).conflate().map { reading ->
            SensorManager.getRotationMatrixFromVector(matrix, reading.rotation)
            val errorRad = reading.rotation.getOrElse(ERROR_INDEX) { UNKNOWN_ERROR }
            MagneticHeading(
                degrees = headingDegrees(matrix, display?.rotation ?: Surface.ROTATION_0),
                needsCalibration = reading.isUnreliable || errorRad > MAX_ERROR_RAD,
            )
        }
    }

    private fun readings(compass: Sensor): Flow<Reading> =
        callbackFlow {
            val listener =
                object : SensorEventListener {
                    private val accuracies = mutableMapOf<Int, Int>()

                    override fun onSensorChanged(event: SensorEvent) {
                        if (event.sensor.type != compass.type) return
                        val isUnreliable = accuracies.values.any { it <= SensorManager.SENSOR_STATUS_ACCURACY_LOW }
                        // Android uses the same array for the next event.
                        trySend(Reading(event.values.copyOf(), isUnreliable))
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor,
                        accuracy: Int,
                    ) {
                        accuracies[sensor.type] = accuracy
                    }
                }
            sensors.registerListener(listener, compass, SensorManager.SENSOR_DELAY_UI)
            // Many phones report the need of calibration only in the magnetometer.
            sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let {
                sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            awaitClose { sensors.unregisterListener(listener) }
        }

    /** One is enough: it changes about one degree each 100 km. */
    private fun declinations(): Flow<Double> =
        flow {
            var place = lastPlace()
            while (place == null) {
                delay(PLACE_RETRY)
                place = lastPlace()
            }
            emit(declinationDegrees(place, clock.now()))
        }

    private class Reading(
        val rotation: FloatArray,
        val isUnreliable: Boolean,
    )

    private data class MagneticHeading(
        val degrees: Double,
        val needsCalibration: Boolean,
    )

    private companion object {
        const val MATRIX_SIZE = 9

        /** Position of the estimated error in the rotation vector. It is negative if it is unknown. */
        const val ERROR_INDEX = 4
        const val UNKNOWN_ERROR = -1f

        /** About 30°: with more, the arrow points to another valley. */
        const val MAX_ERROR_RAD = 0.52f
        val PLACE_RETRY = 1.seconds
    }
}

internal fun declinationDegrees(
    place: UserLocation,
    time: Instant,
): Double =
    GeomagneticField(
        place.position.latitude.toFloat(),
        place.position.longitude.toFloat(),
        // A kilometre up or down does not change the result.
        (place.altitudeM ?: 0.0).toFloat(),
        time.toEpochMilliseconds(),
    ).declination.toDouble()

/** A compass is not more precise, and with decimals it would redraw the map all the time. */
internal fun wholeDegrees(degrees: Double): Double = degrees.roundToInt().mod(FULL_TURN).toDouble()

/**
 * Where the user looks, clockwise from the magnetic north. It adds the direction of the top of the screen
 * to the direction of the rear camera: both are the same when the phone is tilted, the first one rules
 * when it is flat and the second one when it is upright, where the usual azimuth jumps.
 *
 * @param matrix from the axes of the phone to east, north and up, by rows.
 * @param screenRotation one of the constants of [Surface].
 */
internal fun headingDegrees(
    matrix: FloatArray,
    screenRotation: Int,
): Double {
    fun horizontal(row: Int): Double {
        val (x, y, z) = List(AXES) { matrix[row * AXES + it] }
        val top =
            when (screenRotation) {
                Surface.ROTATION_90 -> x
                Surface.ROTATION_180 -> -y
                Surface.ROTATION_270 -> -x
                else -> y
            }
        return (top - z).toDouble()
    }
    return Math.toDegrees(atan2(horizontal(row = 0), horizontal(row = 1)))
}

private const val AXES = 3
private const val FULL_TURN = 360
