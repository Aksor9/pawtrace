package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * References: Flinders Peak to Buninyong is the example of the GDA94 technical manual, and JFK to
 * Heathrow that of GeographicLib. The rest were computed with PROJ 9 (`pyproj.Geod`, WGS84).
 */
class GeodesyTest {
    private val flinders = LatLonE7.ofDegrees(-37.95103341666667, 144.42486788888888)
    private val buninyong = LatLonE7.ofDegrees(-37.65282113888889, 143.92649552777777)
    private val jfk = LatLonE7.ofDegrees(40.6, -73.8)
    private val heathrow = LatLonE7.ofDegrees(51.6, -0.5)

    @Test
    fun `distances match published values`() {
        assertEquals(54_972.271, Geodesy.distanceM(flinders, buninyong), 0.02)
        assertEquals(5_551_759.400, Geodesy.distanceM(jfk, heathrow), 0.02)
    }

    @Test
    fun `bearings match published values`() {
        assertEquals(306.86816, assertNotNull(Geodesy.initialBearingDeg(flinders, buninyong)), 1e-4)
        assertEquals(51.198883, assertNotNull(Geodesy.initialBearingDeg(jfk, heathrow)), 1e-5)
        assertNull(Geodesy.initialBearingDeg(jfk, jfk))
    }

    @Test
    fun `the speed is the distance in the time`() {
        assertEquals(109.945, Geodesy.speedKmh(flinders, buninyong, 30.minutes), 0.001)
        assertEquals(0.0, Geodesy.speedKmh(jfk, jfk, 1.seconds))
        assertEquals(Double.POSITIVE_INFINITY, Geodesy.speedKmh(flinders, buninyong, 0.seconds))
    }

    @Test
    fun `destination matches the reference`() {
        val start = LatLonE7.ofDegrees(42.6955, 0.8520)
        val end = Geodesy.destination(start, 37.0, 1_234.0)
        assertEquals(42.7043712, end.latitude, 1e-7)
        assertEquals(0.8610642, end.longitude, 1e-7)
        assertEquals(start, Geodesy.destination(start, 37.0, 0.0))
        assertFailsWith<IllegalArgumentException> { Geodesy.destination(start, 0.0, -1.0) }
        assertFailsWith<IllegalArgumentException> { Geodesy.destination(start, Double.NaN, 1.0) }
    }

    @Test
    fun `nearly antipodal points fall back to a sphere`() {
        val a = LatLonE7(1, 0)
        val b = LatLonE7.ofDegrees(0.5, 179.5)
        assertEquals(19_936_288.579, Geodesy.distanceM(LatLonE7(0, 0), b), 19_936_288 * 0.006)
        assertTrue(assertNotNull(Geodesy.initialBearingDeg(a, b)) in 0.0..<360.0)
    }

    @Test
    fun `the equator, the poles and the antimeridian are ordinary places`() {
        val degreeOnEquator = Geodesy.distanceM(LatLonE7.ofDegrees(0.0, 10.0), LatLonE7.ofDegrees(0.0, 11.0))
        assertEquals(111_319.491, degreeOnEquator, 0.01)
        val acrossAntimeridian =
            Geodesy.distanceM(LatLonE7.ofDegrees(0.0, 179.5), LatLonE7.ofDegrees(0.0, -179.5))
        assertEquals(111_319.491, acrossAntimeridian, 0.01)
        val pole = Geodesy.distanceM(LatLonE7.ofDegrees(90.0, 0.0), LatLonE7.ofDegrees(90.0, 90.0))
        assertEquals(0.0, pole, 0.01)
    }

    @Test
    fun `distance is symmetric, zero only for the same point, and undone by destination`() {
        val random = Random(42)
        repeat(2_000) {
            val a = random.position()
            val b = random.position()
            assertEquals(Geodesy.distanceM(a, b), Geodesy.distanceM(b, a), 0.001)
            assertEquals(0.0, Geodesy.distanceM(a, a))

            val bearing = random.nextDouble(0.0, 360.0)
            val distance = random.nextDouble(1.0, 50_000.0)
            val end = Geodesy.destination(a, bearing, distance)
            assertEquals(distance, Geodesy.distanceM(a, end), 0.02)
        }
    }
}

internal fun Random.position(maxLatitude: Double = 85.0): LatLonE7 =
    LatLonE7.ofDegrees(nextDouble(-maxLatitude, maxLatitude), nextDouble(-180.0, 180.0))
