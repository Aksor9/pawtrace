package org.pawtrace.core.geo

import org.pawtrace.core.model.Geofence.Shape
import org.pawtrace.core.model.LatLonE7
import java.util.Locale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShapesAndFormatsTest {
    private fun at(
        latitude: Double,
        longitude: Double,
    ) = LatLonE7.ofDegrees(latitude, longitude)

    private fun square(
        south: Double,
        west: Double,
        side: Double,
    ) = listOf(at(south, west), at(south, west + side), at(south + side, west + side), at(south + side, west))

    @Test
    fun `a polygon excludes its holes`() {
        val field = Shape.Polygon(square(42.0, 0.0, 1.0), holes = listOf(square(42.4, 0.4, 0.2)))
        assertTrue(at(42.1, 0.1) in field)
        assertFalse(at(42.5, 0.5) in field)
        assertFalse(at(43.1, 0.5) in field)
        assertFalse(at(42.5, -0.1) in field)
    }

    @Test
    fun `a concave polygon`() {
        val u =
            Shape.Polygon(
                listOf(
                    at(0.0, 0.0),
                    at(0.0, 3.0),
                    at(3.0, 3.0),
                    at(3.0, 2.0),
                    at(1.0, 2.0),
                    at(1.0, 1.0),
                    at(3.0, 1.0),
                    at(3.0, 0.0),
                ),
            )
        assertTrue(at(2.0, 0.5) in u)
        assertTrue(at(2.0, 2.5) in u)
        assertFalse(at(2.0, 1.5) in u)
    }

    /** The sides go north-east and north-west, so the longitude where they cross depends on the latitude. */
    @Test
    fun `a polygon with slanted sides`() {
        val triangle = Shape.Polygon(listOf(at(40.0, 1.0), at(40.0, 5.0), at(44.0, 3.0)))
        // At 41 degrees it goes from 1.5 to 4.5, and at 43 from 2.5 to 3.5.
        listOf(41.0 to 1.5..4.5, 43.0 to 2.5..3.5).forEach { (latitude, inside) ->
            assertTrue(at(latitude, inside.start + 0.01) in triangle)
            assertTrue(at(latitude, inside.endInclusive - 0.01) in triangle)
            assertFalse(at(latitude, inside.start - 0.01) in triangle)
            assertFalse(at(latitude, inside.endInclusive + 0.01) in triangle)
        }
        // Level with a corner, the two sides that meet there count once.
        val diamond = Shape.Polygon(listOf(at(0.0, 1.0), at(1.0, 2.0), at(2.0, 1.0), at(1.0, 0.0)))
        assertTrue(at(1.0, 1.0) in diamond)
        assertFalse(at(1.0, -1.0) in diamond)
        assertFalse(at(2.0, 0.0) in diamond)
        assertFalse(at(0.0, 0.0) in diamond)
    }

    @Test
    fun `a polygon may cross the antimeridian`() {
        val fiji = Shape.Polygon(listOf(at(-19.0, 177.0), at(-19.0, -178.0), at(-16.0, -178.0), at(-16.0, 177.0)))
        assertTrue(at(-17.0, 179.9) in fiji)
        assertTrue(at(-17.0, -179.0) in fiji)
        assertFalse(at(-17.0, -177.0) in fiji)
        assertFalse(at(-17.0, 0.0) in fiji)
    }

    @Test
    fun `a circle uses the geodesic distance`() {
        val center = at(42.7, 0.85)
        val circle = Shape.Circle(center, 300.0)
        assertTrue(Geodesy.destination(center, 80.0, 299.0) in circle)
        assertFalse(Geodesy.destination(center, 80.0, 301.0) in circle)
    }

    @Test
    fun `simplifying a straight line leaves its ends`() {
        val line = (0..20_000).map { at(42.0 + it * 1e-6, 0.0) }
        assertEquals(listOf(line.first(), line.last()), TrackSimplifier.simplify(line, 5.0))
    }

    /** 40 m to one side of a line of 1.4 km towards the north-east. */
    @Test
    fun `simplifying measures the distance to a slanted line`() {
        val start = at(42.0, 0.0)
        val end = Geodesy.destination(start, 45.0, 1_400.0)
        val middle = Geodesy.destination(start, 45.0, 700.0)
        listOf(135.0, 315.0).forEach { side ->
            val track = listOf(start, Geodesy.destination(middle, side, 40.0), end)
            assertEquals(track, TrackSimplifier.simplify(track, 39.0))
            assertEquals(listOf(start, end), TrackSimplifier.simplify(track, 41.0))
        }
        // Beyond the end, the distance is the one to the end.
        val overshoot = listOf(start, Geodesy.destination(end, 45.0, 40.0), end)
        assertEquals(overshoot, TrackSimplifier.simplify(overshoot, 39.0))
        assertEquals(listOf(start, end), TrackSimplifier.simplify(overshoot, 41.0))
    }

    @Test
    fun `simplifying keeps the corners and bounds the error`() {
        val corner = listOf(at(42.0, 0.0), at(42.001, 0.0), at(42.001, 0.001))
        assertEquals(corner, TrackSimplifier.simplify(corner, 5.0))
        assertEquals(corner, TrackSimplifier.simplify(corner, 0.0))
        assertEquals(corner.take(2), TrackSimplifier.simplify(corner.take(2), 5.0))
        val loop = listOf(corner[0], corner[1], corner[0])
        assertEquals(loop, TrackSimplifier.simplify(loop, 5.0))
        assertFailsWith<IllegalArgumentException> { TrackSimplifier.simplify(corner, -1.0) }

        val random = Random(3)
        val walk =
            generateSequence(at(42.0, 0.0)) {
                Geodesy.destination(it, random.nextDouble(360.0), 10.0)
            }.take(500).toList()
        val simple = TrackSimplifier.simplify(walk, 20.0)
        assertTrue(simple.size < walk.size)
        // Dense samples along the simplified line stand in for the distance to it.
        val samples =
            simple.zipWithNext().flatMap { (a, b) ->
                (0..100).map {
                    at(
                        a.latitude + (b.latitude - a.latitude) * it / 100,
                        a.longitude + (b.longitude - a.longitude) * it / 100,
                    )
                }
            }
        assertTrue(walk.all { point -> samples.minOf { Geodesy.distanceM(point, it) } < 21.0 })
    }

    @Test
    fun `text formats do not depend on the language`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val place = at(42.6955, 0.8520)
            assertEquals("42.695500, 0.852000", CoordinateFormatter.decimal(place))
            assertEquals("42°41'43.80\"N 0°51'07.20\"E", CoordinateFormatter.dms(place))
            assertEquals("31T 324054 4729238", CoordinateFormatter.utm(place))
            assertEquals("33°00'00.00\"S 71°00'00.00\"W", CoordinateFormatter.dms(at(-32.999999, -70.999999)))
            assertNull(CoordinateFormatter.utm(at(89.0, 0.0)))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
