package org.pawtrace.core.domain.backup

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.alert.DefaultAlertRules
import org.pawtrace.core.domain.map.MapKeys
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.AlertScope
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MapSourcePolicy
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.Reception
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.core.model.TileFormat
import org.pawtrace.core.model.TileServer
import org.pawtrace.core.model.TrackingGap
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserMarker
import org.pawtrace.core.model.UserTrackPoint
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.ImmediateDispatchers
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryCollarCopyRepository
import org.pawtrace.core.testing.fake.InMemoryGatewayRepository
import org.pawtrace.core.testing.fake.InMemoryHistoryArchive
import org.pawtrace.core.testing.fake.InMemoryMapSourceRegistry
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTextFiles
import org.pawtrace.core.testing.fake.InMemoryUserTrackRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val PASSWORD = "perras de montaña"
private val luna = SubjectId("luna")
private val nusta = SubjectId("nusta")

class BackupsTest {
    /** Any file goes from one phone to the other. */
    private val files = InMemoryTextFiles()
    private val old = Phone(files)
    private val new = Phone(files)

    private class Phone(
        files: InMemoryTextFiles,
    ) {
        val clock = FakeClock(Samples.START + 5.hours)
        val settings = InMemorySettingsRepository()
        val subjects = InMemorySubjectRepository()
        val nodes = InMemoryNodeRepository()
        val copies = InMemoryCollarCopyRepository()
        val positions = InMemoryPositionRepository(nodes)
        val outings = InMemoryOutingRepository(positions)
        val gateways = InMemoryGatewayRepository()
        val alerts = InMemoryAlertRepository()
        val places = InMemoryPlaceRepository()
        val sources = InMemoryMapSourceRegistry()
        val keys = MapKeys(InMemorySecretStore())
        val channels = GroupChannels(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value)
        val pins = nodePins()
        val track = InMemoryUserTrackRepository(outings)
        val archive = InMemoryHistoryArchive(outings, positions, track)
        val backups =
            Backups(
                BackupStores(
                    AnimalStores(subjects, nodes, copies, archive, pins),
                    gateways,
                    alerts,
                    places,
                    MapStores(sources, keys),
                    channels,
                    settings,
                ),
                files,
                clock,
                ImmediateDispatchers,
            )

        /** Everything that a backup has to bring back. */
        suspend fun everything(): List<Any?> =
            listOf(
                settings.settings.first(),
                subjects.species.first(),
                subjects.subjects.first(),
                subjects.groups.first(),
                // The other phone has not heard them yet.
                nodes.nodes.first().map {
                    it.copy(
                        lastHeardAt = null,
                        lastSnr = null,
                        lastRssi = null,
                        hopsAway = null,
                    )
                },
                nodes.assignments
                    .first()
                    .filter { it.isActive }
                    .map { Triple(it.subjectId, it.nodeNum, it.publicKey) },
                nodes.collars.first(),
                copies.copies.first(),
                gateways.gateways.first(),
                alerts.rules.first().toSet(),
                places.geofences.first().toSet(),
                places.markers.first().toSet(),
                sources.sources.first(),
                sources.own.first(),
                channels.read(),
                keys.read(tiles.id),
                pins.read(Samples.NODE),
                pins.at(ADDRESS),
            )

        suspend fun open(password: String? = PASSWORD) = backups.open("file", password)

        suspend fun restore(password: String? = PASSWORD) =
            backups.restore(assertIs<AppResult.Ok<OpenBackup>>(open(password)).value)
    }

    private suspend fun Phone.fill() {
        settings.set(Defaults.ALERT_LEASH_DISTANCE_M, 750)
        settings.set(Defaults.UI_KEEP_SCREEN_ON, !Defaults.UI_KEEP_SCREEN_ON.default)
        settings.set(Defaults.DEMO_ANIMAL_SOURCE, AnimalSource.COLLARS)
        subjects.saveSpecies(listOf(Samples.DOG, Species(SpeciesId("goat"), "Goat", "paw", 25)))
        subjects.save(
            Samples.subject("Luna", "luna").copy(
                notes = "Bites\nAnd barks",
                identification = "Chip 123",
                overrides = SubjectOverrides(60, 3, 9, 400, 25, outingModeEnabled = true),
            ),
        )
        subjects.save(Samples.subject("Ñusta 🐐", "nusta").copy(speciesId = SpeciesId("goat"), archived = true))
        subjects.saveGroup(SubjectGroup(GroupId("home"), "Home", setOf(luna, nusta)))
        nodes.update(Node(Samples.NODE, "Collar 1", "C1", "TRACKER_T1000_E", "TRACKER", PublicKey("a2V5"), "2.7.15"))
        nodes.assign(luna, Samples.NODE, Samples.START)
        gateways.save(Gateway(GatewayId("ble"), "Mine", GatewayTarget.Ble("AA:BB"), isDefault = true, NodeNum(9)))
        gateways.save(Gateway(GatewayId("tcp"), "Home", GatewayTarget.Tcp("192.168.1.5", 4403)))
        gateways.save(Gateway(GatewayId("usb"), "Cable", GatewayTarget.Usb("1-1", 115_200)))
        places.saveGeofences(zones)
        places.saveMarker(car)
        rules.forEach { alerts.saveRule(it) }
        sources.add(tiles, areTermsAccepted = true)
        keys.save(tiles.id, Secret("my map key"))
        channels.create("Animals")
        pins.save(Samples.NODE, NodePin("482913"), GatewayTarget.Ble(ADDRESS))
        outings.start(walk)
        outings.openGap(walk.id, Samples.START + 1.hours)
        fixes.forEach { positions.ingest(it) }
    }

    private val a = Samples.PLACE
    private val zones =
        listOf(
            Geofence(GeofenceId("round"), "Farm", Geofence.Shape.Circle(a, 120.5)),
            Geofence(
                GeofenceId("corners"),
                "Meadow",
                Geofence.Shape.Polygon(listOf(a, a.copy(latE7 = a.latE7 + 5_000), a.copy(lonE7 = a.lonE7 + 5_000))),
            ),
        )
    private val car = UserMarker(MarkerId("car"), "Car", "car", a)

    private fun common(id: String) = RuleCommon(RuleId(id), Severity.CRITICAL, cooldown = 90.seconds)

    private val rules: List<AlertRule> =
        DefaultAlertRules.all.drop(1) +
            AlertRule.LeashDistance(common("leash"), 300, LeashReference.Marker(car.id), car.id) +
            AlertRule.Speed(common("speed").copy(scope = AlertScope.Subjects(setOf(luna))), 40, 30.seconds) +
            AlertRule.GeofenceCrossing(
                common("zone").copy(scope = AlertScope.Groups(setOf(GroupId("home"))), enabled = false),
                GeofenceId("round"),
                GeofenceTrigger.EXIT,
            )
    private val cut = OutingCut(Samples.START + 2.minutes, Samples.START + 2.hours, setOf(luna))
    private val walk = Outing(OutingId("walk"), "Peña", Samples.START, subjects = setOf(luna), notes = "Fog", cut = cut)
    private val fixes: List<PositionFix> =
        listOf(
            Samples.fix(1, subject = luna, packetId = 0xFFFF_FFFFL).copy(
                outingId = walk.id,
                rxTime = Samples.START + 61.seconds,
                altitudeM = -4,
                pdop = 1.25,
                satellitesInView = 11,
                precisionBits = 32,
                reception = Reception(-7.25f, -101, 2),
            ),
            Samples.fix(2, subject = luna).copy(timeApproximate = true, gatewayId = GatewayId("ble")),
            Samples.fix(3, subject = luna, source = PositionSource.NODEDB),
            Samples.fix(4, subject = luna, packetId = 4),
            Samples.fix(5, subject = luna, packetId = 5),
        )

    @Test
    fun `another phone ends up as this one`() =
        runTest {
            old.fill()
            old.nodes.saveCollar(Samples.owned(Samples.NODE, Samples.START))
            // Nobody wears the second one now, and it can also need its copy.
            old.copies.save(Samples.collarCopy(Samples.NODE, "Luna"))
            old.copies.save(Samples.collarCopy(NodeNum(8), "Spare"))
            assertEquals(AppResult.Ok(Unit), old.backups.save("file", withHistory = true, PASSWORD))
            new.settings.set(Defaults.DEMO_ANIMAL_SOURCE, AnimalSource.COLLARS)
            // It is not in the backup, because the other phone has the usual one.
            new.settings.set(Defaults.ALERT_CONFIRM_FIXES, Defaults.ALERT_CONFIRM_FIXES.default + 1)

            val open = assertIs<AppResult.Ok<OpenBackup>>(new.open()).value
            assertEquals(listOf(0, 1, 5), listOf(open.knownAnimals, open.outings, open.positions))
            assertEquals(emptyList(), new.subjects.subjects.first(), "Opening it changes nothing")
            assertEquals(AppResult.Ok(Unit), new.backups.restore(open))

            old.everything().zip(new.everything()).forEach { (expected, actual) -> assertEquals(expected, actual) }
            assertEquals(fixes, new.positions.track(luna, Samples.START).first())
            val past =
                new.archive
                    .outings()
                    .getOrNull()!!
                    .single()
            // It was in progress, and nobody is going to end it in the other phone.
            assertEquals(walk.copy(endedAt = old.clock.now()), past.outing)
            assertEquals(listOf(TrackingGap(Samples.START + 1.hours, old.clock.now())), past.gaps)
        }

    @Test
    fun `restoring it twice changes nothing`() =
        runTest {
            old.fill()
            old.backups.save("file", withHistory = true, PASSWORD)
            new.restore()
            val once = new.everything()
            assertEquals(2, assertIs<AppResult.Ok<OpenBackup>>(new.open()).value.knownAnimals)
            assertEquals(AppResult.Ok(Unit), new.restore())
            assertEquals(once, new.everything())
            assertEquals(
                5,
                new.positions
                    .track(luna, Samples.START)
                    .first()
                    .size,
            )
            assertEquals(
                1,
                new.nodes.assignments
                    .first()
                    .size,
            )
        }

    @Test
    fun `without a password there are no keys`() =
        runTest {
            old.fill()
            old.backups.save("file", withHistory = false, password = null)
            val text = files.files.getValue("file")
            assertFalse("Animals" in text || "bXkgbWFwIGtleQ" in text || "482913" in text || "secrets" in text)
            assertEquals(1, text.trimEnd().lines().size, "Without history it is a single document")

            new.channels.create("Mine")
            val mine = new.channels.read()
            assertEquals(AppResult.Ok(Unit), new.restore(password = null))
            assertEquals(mine, new.channels.read())
            assertNull(new.keys.read(tiles.id).getOrNull())
            assertEquals(emptyList(), new.archive.outings().getOrNull())
            assertEquals(
                2,
                new.subjects.subjects
                    .first()
                    .size,
            )
        }

    @Test
    fun `with a password nobody else reads it`() =
        runTest {
            old.fill()
            old.backups.save("file", withHistory = true, PASSWORD)
            val text = files.files.getValue("file")
            listOf("Luna", "Animals", "a1b2c3d4", "latE7", "2026-01-01").forEach { assertFalse(it in text, it) }
            assertEquals(AppResult.Err(AppError.PasswordNeeded), new.open(password = null))
            assertEquals(AppResult.Err(AppError.WrongPassword), new.open("another one"))
        }

    @Test
    fun `what was here and is not in the backup stays`() =
        runTest {
            old.fill()
            old.backups.save("file", withHistory = false, PASSWORD)
            new.subjects.saveSpecies(Samples.DOG)
            new.subjects.save(Samples.subject("Kira"))
            new.subjects.save(Samples.subject("Moon", "luna").copy(photoUri = "moon.jpg"))
            new.nodes.assign(SubjectId("Kira"), Samples.NODE, Samples.START)
            // The same node with another identity, as after setting it up again.
            new.gateways.save(Gateway(GatewayId("other"), "My node", GatewayTarget.Ble("AA:BB")))
            new.restore()

            val animals =
                new.subjects.subjects
                    .first()
                    .associate { it.name to it.photoUri }
            assertEquals(mapOf("Kira" to null, "Luna" to "moon.jpg", "Ñusta 🐐" to null), animals)
            val worn =
                new.nodes.assignments
                    .first()
                    .filter(NodeAssignment::isActive)
            assertEquals(mapOf(luna to Samples.NODE), worn.associate { it.subjectId to it.nodeNum })
            assertEquals(
                setOf("Home", "Cable", "My node"),
                new.gateways.gateways
                    .first()
                    .map { it.displayName }
                    .toSet(),
            )
        }

    @Test
    fun `a file that is cut, mixed or repeated is not read`() =
        runTest {
            old.fill()
            old.backups.save("file", withHistory = true, PASSWORD)
            val lines =
                files.files
                    .getValue("file")
                    .trimEnd()
                    .lines()
            assertTrue(lines.size > 3)
            val wrong =
                listOf(
                    lines.dropLast(1),
                    lines.take(1),
                    lines.drop(1),
                    lines - lines[1],
                    lines + lines.last(),
                    listOf(lines[0], lines[2], lines[1]) + lines.drop(3),
                    lines.take(1) + lines,
                    emptyList(),
                )
            wrong.forEachIndexed { index, text ->
                files.files["file"] = text.joinToString("\n")
                assertEquals(AppResult.Err(AppError.DocumentUnreadable), new.open(), "$index")
            }
            files.files["file"] = lines[0].replace("\"version\":1", "\"version\":2")
            assertEquals(AppResult.Err(AppError.DocumentTooNew), new.open())
        }

    /** Whoever has this file has to be able to read it in ten years, so this text never changes (ADR-015). */
    @Test
    fun `the first version of the document`() =
        runTest {
            old.fill()
            old.backups.save("file", withHistory = true, password = null)
            val text = javaClass.getResource("/backup/backup-1.jsonl")!!.readText()
            assertEquals(text, files.files.getValue("file"))
            files.files["file"] = text
            assertEquals(AppResult.Ok(Unit), new.restore(password = null))
            assertEquals(
                old.places.geofences
                    .first()
                    .toSet(),
                new.places.geofences
                    .first()
                    .toSet(),
            )
        }

    @Test
    fun `where the user went is also history`() =
        runTest {
            old.fill()
            val start = UserLocation(Samples.PLACE, Samples.START, accuracyM = 4.5, altitudeM = 1_200.5)
            val places =
                listOf(
                    start,
                    start.copy(time = start.time + 10.seconds, altitudeM = null),
                    start.copy(time = start.time + 20.seconds, accuracyM = null),
                )
            places.forEach { old.track.add(UserTrackPoint(walk.id, it)) }
            old.backups.save("file", withHistory = true, password = null)
            val first =
                files.files
                    .getValue("file")
                    .lines()
                    .first { "track" in it }
            // It never changes, as the rest of the document.
            assertEquals(
                """{"format":"pawtrace-history","version":1,"content":{"part":2,"track":{"walk":[""" +
                    """{"latE7":426315000,"lonE7":6577000,"time":"2026-01-01T10:00:00Z",""" +
                    """"altitudeM":1200.5,"accuracyM":4.5},""" +
                    """{"latE7":426315000,"lonE7":6577000,"time":"2026-01-01T10:00:10Z","accuracyM":4.5}]}}}""",
                first,
            )
            assertEquals(AppResult.Ok(Unit), new.restore(password = null))
            assertEquals(places, new.track.ofOuting(walk.id).first())
            assertEquals(fixes, new.positions.track(luna, Samples.START).first())
        }

    @Test
    fun `a phone without anything also has a backup`() =
        runTest {
            assertEquals(AppResult.Ok(Unit), old.backups.save("file", withHistory = true, PASSWORD))
            assertEquals(AppResult.Ok(Unit), new.restore())
            assertEquals(AppResult.Ok(null), new.channels.read())
        }

    private companion object {
        const val ADDRESS = "24:6F:28:AA:BB:CC"
        val tiles =
            MapSource(
                id = MapSourceId("mine"),
                names = mapOf("en" to "My map"),
                kind = MapSourceKind.RASTER,
                strategy = DownloadStrategy.XYZ_TILES,
                urls = listOf("https://tiles.example/{z}/{x}/{y}.png?key={key}"),
                attribution = "Example",
                license = "CC BY",
                policy = MapSourcePolicy(true, 15, 1_000_000, requiresApiKey = true, "https://tiles.example/terms"),
                tiles = TileServer(TileFormat.PNG, mapOf(15 to 20_000L)),
            )
    }
}
