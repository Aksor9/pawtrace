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
 * Heathrow that of GeographicLib. The rest were computed with PROJ 9 (`pyproj.Geod`, WGS84) and with
 * GeographicLib.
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

    /** So long that the small terms of the series count. */
    @Test
    fun `lines across half the world match the reference`() {
        listOf(
            listOf(5.0, 0.0, 60.0, 120.0, 11_125_578.983, 26.1231926),
            listOf(-70.0, 10.0, 65.0, -150.0, 18_994_218.341, 246.0654313),
            listOf(0.0, 0.0, 0.0, 90.0, 10_018_754.171, 90.0),
            listOf(1.0, 0.0, 1.0, 170.0, 18_901_258.684, 78.1051882),
            listOf(80.0, 0.0, 80.0, 90.0, 1_575_399.991, 45.4385190),
        ).forEach { line ->
            val (from, to) = line.take(4).chunked(2).map { (lat, lon) -> LatLonE7.ofDegrees(lat, lon) }
            assertEquals(line[4], Geodesy.distanceM(from, to), 0.002, "$line")
            assertEquals(line[5], assertNotNull(Geodesy.initialBearingDeg(from, to)), 1e-6, "$line")
        }
        listOf(
            listOf(10.0, 20.0, 33.0, 9e6, 57.5364233, 108.7260332),
            listOf(-45.0, 170.0, 100.0, 1.5e7, 24.4784719, -60.0787436),
            listOf(60.0, -10.0, 200.0, 1.2e7, -45.8373152, -37.7063041),
        ).forEach { line ->
            val end = Geodesy.destination(LatLonE7.ofDegrees(line[0], line[1]), line[2], line[3])
            assertEquals(line[4], end.latitude, 1.5e-7, "$line")
            assertEquals(line[5], end.longitude, 1.5e-7, "$line")
        }
    }

    @Test
    fun `nearly antipodal points fall back to a sphere`() {
        val origin = LatLonE7(0, 0)
        listOf(
            Triple(origin, LatLonE7.ofDegrees(0.5, 179.7), 19_944_127.421),
            Triple(LatLonE7.ofDegrees(-30.0, 0.0), LatLonE7.ofDegrees(29.9, 179.8), 19_989_832.828),
            Triple(LatLonE7.ofDegrees(40.0, -5.0), LatLonE7.ofDegrees(-39.8, 175.1), 19_981_134.450),
        ).forEach { (from, to, distance) ->
            assertEquals(distance, Geodesy.distanceM(from, to), distance * 0.006)
        }
        // On the sphere, the angle whose tangent is sin(0.3°) / tan(0.5°).
        assertEquals(30.9630, assertNotNull(Geodesy.initialBearingDeg(origin, LatLonE7.ofDegrees(0.5, 179.7))), 1e-3)
        val oblique = Geodesy.initialBearingDeg(LatLonE7.ofDegrees(40.0, -5.0), LatLonE7.ofDegrees(-39.8, 175.1))
        assertEquals(338.9820, assertNotNull(oblique), 1e-3)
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
