package org.pawtrace.core.model

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class ModelValidationTest {
    private val now = Instant.parse("2026-01-01T10:00:00Z")
    private val place = LatLonE7.ofDegrees(42.6955, 0.8520)
    private val node = NodeNum(0xA1B2C3D4)
    private val subject = Subject(SubjectId("s1"), "Luna", SpeciesId("dog"), ColorArgb(0xFFFF8800), "paw")
    private val common = RuleCommon(RuleId("r"), Severity.WARNING)
    private val fix = PositionFix(node, place, fixTime = now - 5.minutes, rxTime = now, source = PositionSource.RADIO)
    private val policy = MapSourcePolicy(true, 15, 1_000, false, "https://example.org/terms")
    private val source =
        MapSource(
            id = MapSourceId("base"),
            names = mapOf("en" to "Base"),
            kind = MapSourceKind.VECTOR,
            strategy = DownloadStrategy.PMTILES_EXTRACT,
            urls = listOf("https://example.org/a.pmtiles"),
            attribution = "OSM",
            license = "ODbL-1.0",
            policy = policy,
        )
    private val tiles = "https://example.org/{z}/{x}/{y}.png"
    private val bounds = BoundingBox(LatLonE7.ofDegrees(42.0, 0.0), LatLonE7.ofDegrees(43.0, 1.0))
    private val region =
        OfflineRegion(RegionId("g"), source.id, source.look, "Aneto", bounds, 0, 14, RegionStatus.QUEUED)

    @TestFactory
    fun `invalid values are rejected`(): List<DynamicTest> =
        listOf<Pair<String, () -> Any>>(
            "heading of a full turn" to { Heading(360.0) },
            "heading below zero" to { Heading(-0.1) },
            "location with negative accuracy" to { UserLocation(place, now, accuracyM = -1.0) },
            "location with negative speed" to { UserLocation(place, now, speedMps = -1.0) },
            "news about another node" to { Node(node).updatedWith(Node(NodeNum(1))) },
            "blank subject id" to { SubjectId(" ") },
            "blank species id" to { SpeciesId("") },
            "blank group id" to { GroupId("") },
            "blank outing id" to { OutingId("") },
            "blank gateway id" to { GatewayId("") },
            "blank rule id" to { RuleId("") },
            "blank event id" to { AlertEventId("") },
            "blank geofence id" to { GeofenceId("") },
            "blank marker id" to { MarkerId("") },
            "blank source id" to { MapSourceId("") },
            "blank region id" to { RegionId("") },
            "bad date pattern" to { DatedAddress("{", 7) },
            "too many days" to { DatedAddress("yyyyMMdd", 61) },
            "negative days" to { DatedAddress("yyyyMMdd", -1) },
            "date without pattern" to { source.copy(urls = listOf("https://example.org/{date}.pmtiles")) },
            "tile server without format" to {
                source.copy(
                    strategy = DownloadStrategy.XYZ_TILES,
                    urls = listOf(tiles),
                )
            },
            "tile server without row" to {
                source.copy(
                    strategy = DownloadStrategy.XYZ_TILES,
                    urls = listOf("https://example.org/{z}/{x}"),
                    tiles = TileServer(TileFormat.PNG, mapOf(0 to 1L)),
                )
            },
            "tile sizes" to { TileServer(TileFormat.PNG, emptyMap()) },
            "tile size of zero" to { TileServer(TileFormat.PNG, mapOf(0 to 0L)) },
            "node zero" to { NodeNum(0) },
            "broadcast address as node" to { NodeNum(0xFFFF_FFFF) },
            "latitude above 90" to { LatLonE7.ofDegrees(90.1, 0.0) },
            "longitude below -180" to { LatLonE7.ofDegrees(0.0, -180.1) },
            "raw latitude" to { LatLonE7(900_000_001, 0) },
            "raw longitude" to { LatLonE7(0, 1_800_000_001) },
            "transparent colour" to { ColorArgb(0x00FF8800) },
            "colour overflow" to { ColorArgb(0x1_FFFF_FFFF) },
            "blank subject name" to { subject.copy(name = " ") },
            "blank subject icon" to { subject.copy(iconKey = "") },
            "species speed" to { Species(SpeciesId("dog"), "Dog", "paw", maxSpeedKmh = 0) },
            "blank species name" to { Species(SpeciesId("dog"), "", "paw") },
            "blank group name" to { SubjectGroup(GroupId("g"), "") },
            "negative hops" to { Node(node, hopsAway = -1) },
            "battery over 100" to { Node(node, batteryPct = 101) },
            "telemetry battery" to { Telemetry(node, now, batteryPct = -1) },
            "blank public key" to { PublicKey("") },
            "assignment ends before start" to { NodeAssignment(subject.id, node, now, now - 1.minutes) },
            "zero DOP" to { fix.copy(pdop = 0.0) },
            "zero precision bits" to { fix.copy(precisionBits = 0) },
            "33 precision bits" to { fix.copy(precisionBits = 33) },
            "negative satellites" to { fix.copy(satellitesInView = -1) },
            "node database position without time" to
                { fix.copy(fixTime = now, source = PositionSource.NODEDB, timeApproximate = true) },
            "approximate time other than the reception" to { fix.copy(timeApproximate = true) },
            "negative channel" to { ChannelRef(-1) },
            "outing ends before start" to { Outing(OutingId("o"), "Aneto", now, now - 1.minutes) },
            "blank outing name" to { Outing(OutingId("o"), "", now) },
            "empty group scope" to { AlertScope.Groups(emptySet()) },
            "empty subject scope" to { AlertScope.Subjects(emptySet()) },
            "zero leash" to { AlertRule.LeashDistance(common, maxDistanceM = 0) },
            "battery threshold" to { AlertRule.LowBattery(common, thresholdPct = 120) },
            "zero disconnection" to { AlertRule.GatewayDisconnected(common, after = Duration.ZERO) },
            "zero speed" to { AlertRule.Speed(common, 0, 1.minutes) },
            "zero immobile radius" to { AlertRule.Immobile(common, radiusM = 0) },
            "zero time at speed" to { AlertRule.Speed(common, 20, Duration.ZERO) },
            "zero immobile time" to { AlertRule.Immobile(common, duration = Duration.ZERO) },
            "alert of a negative distance" to { AlertDetails.Distance(distanceM = -1, limitM = 300) },
            "alert of a zero limit" to { AlertDetails.Distance(distanceM = 10, limitM = 0) },
            "alert of a battery over 100" to { AlertDetails.BatteryLevel(101) },
            "alert of a zero speed" to { AlertDetails.Pace(0) },
            "alert of a still animal at a negative distance" to { AlertDetails.Stillness(now, distanceM = -1) },
            "gap that ends before it starts" to { TrackingGap(now, now - 1.minutes) },
            "negative immobile distance" to { AlertRule.Immobile(common, minDistanceFromUserM = -1) },
            "acknowledged before fired" to { event().copy(acknowledgedAt = now - 1.minutes) },
            "resolved before fired" to { event().copy(resolvedAt = now - 1.minutes) },
            "circle without radius" to { Geofence.Shape.Circle(place, 0.0) },
            "ring of two vertices" to { Geofence.Shape.Polygon(listOf(place, place)) },
            "blank geofence" to { Geofence(GeofenceId("g"), "", Geofence.Shape.Circle(place, 5.0)) },
            "blank marker" to { UserMarker(MarkerId("m"), "", "car", place) },
            "blank BLE address" to { GatewayTarget.Ble("") },
            "blank host" to { GatewayTarget.Tcp("", 4403) },
            "port zero" to { GatewayTarget.Tcp("node.local", 0) },
            "zero baud" to { GatewayTarget.Usb("usb", 0) },
            "blank USB device" to { GatewayTarget.Usb("", 9600) },
            "blank scenario" to { GatewayTarget.Simulated("") },
            "blank gateway name" to { Gateway(GatewayId("g"), "", GatewayTarget.Simulated("walk")) },
            "source over HTTP" to { source.copy(urls = listOf("http://example.org")) },
            "remote source without URL" to { source.copy(urls = emptyList()) },
            "source without name" to { source.copy(names = emptyMap()) },
            "source without attribution" to { source.copy(attribution = "") },
            "policy zoom" to { policy.copy(maxZoomOffline = 30) },
            "policy size" to { policy.copy(maxBytesPerRegion = 0) },
            "upside down bounds" to { BoundingBox(bounds.northEast, bounds.southWest) },
            "inverted zooms" to { region.copy(minZoom = 15) },
            "negative region size" to { region.copy(sizeBytes = -1) },
        ).map { (name, create) -> dynamicTest(name) { assertFailsWith<IllegalArgumentException> { create() } } }

    @Test
    fun `coordinates convert to degrees and back`() {
        assertEquals(426_955_000, place.latE7)
        assertEquals(0.852, place.longitude, 1e-9)
        assertEquals(LatLonE7(-900_000_000, 1_800_000_000), LatLonE7.ofDegrees(-90.0, 180.0))
        assertTrue(LatLonE7(0, 0).isZero)
        assertFalse(LatLonE7(0, 1).isZero)
        assertNull(LatLonE7.ofE7OrNull(900_000_001, 0))
        assertEquals(place, LatLonE7.ofE7OrNull(place.latE7, place.lonE7))
    }

    @Test
    fun `node numbers have the text form of Meshtastic`() {
        assertEquals("!a1b2c3d4", node.userId)
        assertEquals("!00000001", NodeNum(1).userId)
    }

    @Test
    fun `open intervals are active`() {
        assertTrue(NodeAssignment(subject.id, node, now).isActive)
        assertFalse(NodeAssignment(subject.id, node, now, now).isActive)
        assertTrue(Outing(OutingId("o"), "Aneto", now).isActive)
        assertFalse(event().copy(resolvedAt = now).isActive)
    }

    @Test
    fun `bounds may cross the antimeridian`() {
        val fiji = BoundingBox(LatLonE7.ofDegrees(-19.0, 177.0), LatLonE7.ofDegrees(-16.0, -178.0))
        assertTrue(fiji.crossesAntimeridian)
        assertFalse(bounds.crossesAntimeridian)
        assertTrue(fiji.west > fiji.east)
    }

    @Test
    fun `severities are ordered`() {
        assertTrue(Severity.CRITICAL > Severity.WARNING)
        assertTrue(Severity.WARNING > Severity.INFO)
    }

    private fun event() = AlertEvent(AlertEventId("e"), common.id, Severity.WARNING, now, subject.id)

    @Test
    fun `a coordinate as text has all its decimals`() {
        val place = LatLonE7(-1, 1_800_000_000)
        assertEquals("-0.0000001" to "180.0000000", place.latitudeText to place.longitudeText)
        assertEquals("42.6315000", LatLonE7(426_315_000, 0).latitudeText)
    }
}
