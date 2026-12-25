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
