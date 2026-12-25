package org.pawtrace.core.domain.alert

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.alert.AlertBench.Companion.common
import org.pawtrace.core.domain.freshness.Pace
import org.pawtrace.core.domain.tracking.UserPlaceSource
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.DistanceOrigin
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What each type of rule looks at (SDD §13.1), and what it does with bad data (§13.5). */
class AlertRulesTest {
    private val leash = AlertRule.LeashDistance(common("leash"))
    private val stale = AlertRule.StalePosition(common("stale"))
    private val battery = AlertRule.LowBattery(common("battery", Severity.INFO))
    private val gateway = AlertRule.GatewayDisconnected(common("gateway"))

    private fun AlertBench.raised() = changes.filterIsInstance<AlertChange.Raised>()

    private fun AlertBench.details() = raised().last().details

    @Test
    fun `the leash says how far, and from where`() {
        val bench = AlertBench(leash)
        bench.walk(320, 340)
        assertEquals(AlertDetails.Distance(distanceM = 340, limitM = 300), bench.details())

        val fromGateway = AlertBench(leash)
        fromGateway.user = fromGateway.place(Samples.PLACE, UserPlaceSource.GATEWAY)
        fromGateway.walk(320, 340)
        assertEquals(AlertDetails.Distance(340, 300, DistanceOrigin.GATEWAY), fromGateway.details())
    }

    @Test
    fun `the length of the leash is that of the rule, the animal or the settings, in this order`() {
        val short = AlertBench(leash.copy(maxDistanceM = 50))
        assertEquals(AlertPhase.ACTIVE, short.walk(60, 60).last())

        val own = AlertBench(leash)
        val calm = own.luna.copy(overrides = SubjectOverrides(leashDistanceM = 1000))
        own.animals = listOf(own.watched(calm))
        assertEquals(AlertPhase.INACTIVE, own.walk(900, 900).last())
        own.rules = listOf(leash.copy(maxDistanceM = 50))
        assertEquals(AlertPhase.ACTIVE, own.look())
    }

    @Test
    fun `the leash can be tied to a marker`() {
        val car = MarkerId("car")
        val bench = AlertBench(leash.copy(reference = LeashReference.Marker(car)))
        bench.user = null
        assertEquals(AlertPhase.PAUSED, bench.walk(400).last())
        bench.places = AlertPlaces(markers = mapOf(car to Samples.PLACE))
        assertEquals(AlertPhase.ACTIVE, bench.walk(400).last())
        assertEquals(AlertDetails.Distance(400, 300, DistanceOrigin.MARKER), bench.details())
    }

    @Test
    fun `without a place for the user, the leash uses the marker that the user chose for that`() {
        val car = MarkerId("car")
        val rule = leash.copy(fallback = car)
        val bench = AlertBench(rule)
        bench.places = AlertPlaces(markers = mapOf(car to Samples.PLACE))
        bench.user = bench.place(Geodesy.destination(Samples.PLACE, bearingDeg = 90.0, distanceM = 400.0))
        assertEquals(AlertPhase.INACTIVE, bench.walk(400, 400).last())
        bench.user = null
        assertEquals(AlertPhase.ACTIVE, bench.look())
        assertEquals(AlertDetails.Distance(400, 300, DistanceOrigin.MARKER), bench.details())
    }

    @Test
    fun `a leash that has nowhere to measure from says it, if it should be watching`() {
        val car = MarkerId("car")
        val markers = mapOf(car to Samples.PLACE)
        val user = AlertBench().user

        fun AlertRule.isInactive(isOuting: Boolean = true) = listOf(this).isSomeLeashInactive(isOuting, null, markers)

        assertTrue(leash.isInactive())
        assertFalse(leash.copy(fallback = car).isInactive())
        assertFalse(leash.copy(reference = LeashReference.Marker(car)).isInactive())
        assertTrue(leash.copy(reference = LeashReference.Marker(MarkerId("deleted"))).isInactive())
        assertFalse(leash.withEnabled(false).isInactive())
        assertFalse(leash.copy(common = leash.common.copy(outingOnly = true)).isInactive(isOuting = false))
        assertFalse(stale.isInactive())
        assertFalse(listOf(leash).isSomeLeashInactive(isOuting = true, user, markers))
    }

    @Test
    fun `the user can be the one who walks away`() {
        val bench = AlertBench(leash)
        bench.walk(0, 0)
        bench.user = bench.place(Geodesy.destination(Samples.PLACE, bearingDeg = 0.0, distanceM = 350.0))
        assertEquals(AlertPhase.ACTIVE, bench.look())
    }

    @Test
    fun `an old position says nothing about the distance`() {
        val bench = AlertBench(leash)
        bench.walk(100, 400)
        assertEquals(AlertPhase.PAUSED, bench.wait(6.minutes))
        assertTrue(bench.changes.isEmpty())
    }

    @Test
    fun `a position with little accuracy counts if it is far even so`() {
        val bench = AlertBench(leash)
        // 30 times 5 m of error, more than the 100 m of the settings.
        val poor = 30.0
        assertEquals(AlertPhase.INACTIVE, bench.hearAt(400) { it.copy(pdop = poor) })
        assertEquals(AlertPhase.INACTIVE, bench.hearAt(400) { it.copy(pdop = poor) })
        assertEquals(AlertPhase.PENDING, bench.hearAt(460) { it.copy(pdop = poor) })
        assertEquals(AlertPhase.ACTIVE, bench.hearAt(460) { it.copy(pdop = poor) })
        // The animal could still be far.
        bench.hearAt(200) { it.copy(pdop = poor) }
        assertEquals(AlertPhase.ACTIVE, bench.hearAt(200) { it.copy(pdop = poor) })
        bench.hearAt(100) { it.copy(pdop = poor) }
        assertEquals(AlertPhase.INACTIVE, bench.hearAt(100) { it.copy(pdop = poor) })
    }

    @Test
    fun `an approximate time is said`() {
        val bench = AlertBench(leash)
        repeat(2) { bench.hearAt(400) { it.copy(timeApproximate = true) } }
        assertEquals(AlertDetails.Distance(400, 300, isTimeApproximate = true), bench.details())
    }

    @Test
    fun `what the gateway remembered is not news`() {
        val bench = AlertBench(leash, stale)
        repeat(3) { bench.hearAt(900) { it.copy(source = PositionSource.NODEDB) } }
        bench.wait(60.minutes)
        assertTrue(bench.changes.isEmpty())
        bench.clock.setTo(Samples.START)
        bench.edit { it.copy(fixes = emptyList()) }
        bench.walk(400, 400)
        assertEquals(AlertPhase.ACTIVE, bench.hearAt(0) { it.copy(source = PositionSource.NODEDB) })
        assertEquals(AlertPhase.ACTIVE, bench.hearAt(0) { it.copy(source = PositionSource.NODEDB) })
    }

    @Test
    fun `a silence is a warning after 5 positions and critical after 15`() {
        val bench = AlertBench(stale)
        bench.hearAt(0)
        assertEquals(AlertPhase.INACTIVE, bench.wait(5.minutes))
        assertEquals(AlertPhase.ACTIVE, bench.wait(1.seconds))
        assertEquals(AlertDetails.Silence(Samples.START), bench.details())
        bench.wait(10.minutes)
        assertEquals(
            Severity.CRITICAL,
            bench.changes
                .filterIsInstance<AlertChange.Escalated>()
                .single()
                .severity,
        )
        assertEquals(AlertPhase.INACTIVE, bench.hearAt(0))
    }

    @Test
    fun `an animal that was never heard is not missing`() {
        val bench = AlertBench(stale)
        assertEquals(AlertPhase.PAUSED, bench.wait(60.minutes))
    }

    @Test
    fun `the position of yesterday is not a silence yet`() {
        val bench = AlertBench(stale)
        bench.hearAt(0) { it.copy(fixTime = Samples.START - 600.minutes, rxTime = Samples.START - 600.minutes) }
        bench.wait(4.minutes)
        assertTrue(bench.changes.isEmpty())
        assertEquals(AlertPhase.ACTIVE, bench.wait(2.minutes))
        assertEquals(AlertDetails.Silence(Samples.START - 600.minutes), bench.details())
        assertEquals(Severity.WARNING, bench.raised().single().severity)
    }

    @Test
    fun `without the gateway, the silence is not that of the animal`() {
        val bench = AlertBench(stale)
        bench.hearAt(0)
        bench.link = GatewayLink.Down(Samples.START)
        assertEquals(AlertPhase.PAUSED, bench.wait(30.minutes))
        bench.link = GatewayLink.Listening(bench.clock.now())
        assertEquals(AlertPhase.PAUSED, bench.wait(1.minutes))
        assertEquals(AlertPhase.ACTIVE, bench.wait(1.minutes))
    }

    @Test
    fun `nobody knows yet whether a new collar is late`() {
        val bench = AlertBench(stale)
        bench.animals = listOf(bench.watched(bench.luna, Pace(1.minutes, isKnown = false)))
        bench.hearAt(0)
        assertEquals(AlertPhase.INACTIVE, bench.wait(20.minutes))
        assertEquals(AlertPhase.ACTIVE, bench.wait(1.minutes))
    }

    @Test
    fun `the battery warns once, and needs some charge to end`() {
        val bench = AlertBench(battery)
        val phases =
            listOf(null, 21, 20, 18, 22, 25, 26).map { percent ->
                bench.edit { it.copy(batteryPct = percent) }
                bench.look()
            }
        val expected =
            listOf(
                AlertPhase.PAUSED,
                AlertPhase.INACTIVE,
                AlertPhase.ACTIVE,
                AlertPhase.ACTIVE,
                AlertPhase.ACTIVE,
                AlertPhase.ACTIVE,
                AlertPhase.INACTIVE,
            )
        assertEquals(expected, phases)
        assertEquals(AlertDetails.BatteryLevel(20), bench.details())
        assertEquals(Severity.INFO, bench.raised().single().severity)
    }

    @Test
    fun `a rule can have its own battery level`() {
        val bench = AlertBench(battery.copy(thresholdPct = 40))
        bench.edit { it.copy(batteryPct = 35) }
        assertEquals(AlertPhase.ACTIVE, bench.look())
    }

    @Test
    fun `the gateway warns after two minutes, and there is one alert for all the animals`() {
        val bench = AlertBench(gateway)
        bench.animals = listOf(bench.watched(bench.luna), bench.watched(Samples.subject("Nala")))
        bench.link = GatewayLink.Down(Samples.START)
        assertEquals(AlertPhase.PENDING, bench.wait(119.seconds))
        assertEquals(AlertPhase.ACTIVE, bench.wait(1.seconds))
        assertEquals(AlertKey(gateway.common.id), bench.raised().single().key)
        assertEquals(AlertDetails.Silence(Samples.START), bench.details())
        bench.link = GatewayLink.Listening(bench.clock.now())
        assertEquals(AlertPhase.INACTIVE, bench.look())
    }

    @Test
    fun `a gateway that nobody wants is not missing`() {
        val bench = AlertBench(gateway.copy(after = 10.seconds))
        bench.link = GatewayLink.Down(Samples.START)
        assertEquals(AlertPhase.ACTIVE, bench.wait(10.seconds))
        bench.link = GatewayLink.Unwanted
        assertEquals(AlertPhase.INACTIVE, bench.look())
    }

    @Test
    fun `an animal can leave a geofence or enter it`() {
        val farm = Geofence(GeofenceId("farm"), "Farm", Geofence.Shape.Circle(Samples.PLACE, radiusM = 200.0))

        fun phases(trigger: GeofenceTrigger): List<AlertPhase> {
            val bench = AlertBench(AlertRule.GeofenceCrossing(common(), farm.id, trigger))
            assertEquals(AlertPhase.PAUSED, bench.walk(100).single())
            bench.edit { it.copy(fixes = emptyList()) }
            bench.places = AlertPlaces(geofences = mapOf(farm.id to farm))
            return bench.walk(100, 100, 250, 250, 100, 100).also {
                assertEquals(AlertDetails.Crossing("Farm", trigger), bench.details())
            }
        }
        val leaves =
            listOf(
                AlertPhase.INACTIVE,
                AlertPhase.INACTIVE,
                AlertPhase.PENDING,
                AlertPhase.ACTIVE,
                AlertPhase.ACTIVE,
                AlertPhase.INACTIVE,
            )
        assertEquals(leaves, phases(GeofenceTrigger.EXIT))
        val enters =
            listOf(
                AlertPhase.PENDING,
                AlertPhase.ACTIVE,
                AlertPhase.ACTIVE,
                AlertPhase.INACTIVE,
                AlertPhase.PENDING,
                AlertPhase.COOLDOWN,
            )
        assertEquals(enters, phases(GeofenceTrigger.ENTER))
    }

    @Test
    fun `a position with little accuracy can be on either side of a geofence`() {
        val farm = Geofence(GeofenceId("farm"), "Farm", Geofence.Shape.Circle(Samples.PLACE, radiusM = 200.0))
        val bench = AlertBench(AlertRule.GeofenceCrossing(common(), farm.id, GeofenceTrigger.EXIT))
        bench.places = AlertPlaces(geofences = mapOf(farm.id to farm))
        repeat(3) { assertEquals(AlertPhase.PAUSED, bench.hearAt(300) { it.copy(pdop = 30.0) }) }
    }

    @Test
    fun `running is an alert only if it lasts`() {
        val chase = AlertRule.Speed(common(severity = Severity.INFO), thresholdKmh = 20, sustainedFor = 3.minutes)
        val bench = AlertBench(chase)
        // 500 m per minute are 30 km/h.
        val phases = bench.walk(0, 100, 600, 1100, 1600, 2100, 2200)
        val expected =
            listOf(
                AlertPhase.PAUSED,
                AlertPhase.INACTIVE,
                AlertPhase.PENDING,
                AlertPhase.PENDING,
                AlertPhase.ACTIVE,
                AlertPhase.ACTIVE,
                AlertPhase.INACTIVE,
            )
        assertEquals(expected, phases)
        assertEquals(AlertDetails.Pace(30), bench.details())
    }

    @Test
    fun `a jump of the GPS is not a run`() {
        val chase = AlertRule.Speed(common(), thresholdKmh = 20, sustainedFor = 1.minutes)
        val bench = AlertBench(chase)
        // 120 km/h, more than what an animal can do.
        bench.walk(0, 2000, 0, 2000)
        assertTrue(bench.changes.isEmpty())
    }
}
