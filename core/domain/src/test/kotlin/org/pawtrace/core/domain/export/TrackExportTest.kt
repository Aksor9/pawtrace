package org.pawtrace.core.domain.export

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Reception
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.ImmediateDispatchers
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTextFiles
import org.w3c.dom.Element
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.stream.StreamSource
import javax.xml.validation.SchemaFactory
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class TrackExportTest {
    private val luna = Samples.subject("Luna <3 & \"Co\"", id = "luna")
    private val nusta = Samples.subject("Ñusta 🐐", id = "nusta")
    private val walk =
        Outing(OutingId("walk"), "Peña, by night", Samples.START, subjects = setOf(luna.id, nusta.id))
    private val clock = FakeClock(Samples.START + 5.hours)
    private val subjects = InMemorySubjectRepository()
    private val positions = InMemoryPositionRepository()
    private val outings = InMemoryOutingRepository(positions)
    private val files = InMemoryTextFiles()
    private val export =
        TrackExport(subjects, outings, positions, InMemorySettingsRepository(), files, clock, ImmediateDispatchers)
    private val schema =
        SchemaFactory
            .newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
            .newSchema(checkNotNull(javaClass.getResource("/export/gpx-1.1.xsd")))

    /** Some 11 metres further north each minute. */
    private fun fix(
        minute: Int,
        subject: SubjectId = luna.id,
    ): PositionFix =
        Samples
            .fix(minute, subject = subject, packetId = minute.toLong() + subject.value.length * 1_000)
            .copy(position = LatLonE7(426_315_000 + minute * 1_000, -4), altitudeM = -3 + minute, pdop = 1.5)

    /** A walk of Luna with a gap in the middle, and one position of Ñusta. */
    private suspend fun fill() {
        subjects.saveSpecies(Samples.DOG)
        listOf(luna, nusta).forEach { subjects.save(it) }
        outings.start(walk)
        ((0..3) + (60..62)).forEach { positions.ingest(fix(it).copy(outingId = walk.id)) }
        // Nobody can run that fast.
        positions.ingest(
            fix(
                2,
            ).copy(packetId = 7, fixTime = Samples.START + 0.01.hours, position = LatLonE7(0, 1), outingId = walk.id),
        )
        positions.ingest(fix(5, nusta.id).copy(outingId = walk.id, altitudeM = null, pdop = null))
        // On another day.
        positions.ingest(fix(6_000))
    }

    private suspend fun textOf(
        selection: TrackSelection,
        format: TrackFormat,
    ): String {
        val tracks = assertIs<AppResult.Ok<Tracks>>(export.read(selection)).value
        assertFalse(tracks.isEmpty(format))
        assertEquals(AppResult.Ok(Unit), export.write(tracks, format, "file"))
        return files.files.getValue("file")
    }

    private fun Element.all(name: String): List<Element> =
        getElementsByTagName(name).let { nodes -> List(nodes.length) { nodes.item(it) as Element } }

    @Test
    fun `the GPX of an outing is valid and has a track for each animal`() =
        runTest {
            fill()
            val text = textOf(TrackSelection.OfOuting(walk.id), TrackFormat.GPX)
            schema.newValidator().validate(StreamSource(text.reader()))

            val gpx =
                DocumentBuilderFactory
                    .newInstance()
                    .newDocumentBuilder()
                    .parse(text.byteInputStream())
                    .documentElement
            assertEquals(listOf(walk.name, luna.name, nusta.name), gpx.all("name").map { it.textContent })
            assertEquals("2026-01-01T15:00:00Z", gpx.all("time").first().textContent)
            val (ofLuna, ofNusta) = gpx.all("trk")
            // Nobody knows the way in the gap, and the jump is not true.
            assertEquals(listOf(4, 3), ofLuna.all("trkseg").map { it.all("trkpt").size })
            assertEquals(1, ofNusta.all("trkpt").size)
            val first = ofLuna.all("trkpt").first()
            // A small number never has an exponent, that the schema does not allow.
            assertEquals("42.6315000" to "-0.0000004", first.getAttribute("lat") to first.getAttribute("lon"))
            val details = listOf("ele", "time", "pdop").map { first.all(it).single().textContent }
            assertEquals(listOf("-3", "2026-01-01T10:00:00Z", "1.5"), details)
        }

    /** So that the test above could fail. */
    @Test
    fun `the schema refuses what is not GPX`() {
        val namespace = "http://www.topografix.com/GPX/1/1"
        val wrong = """<gpx version="1.1" creator="x" xmlns="$namespace"><trk><trkpt/></trk></gpx>"""
        assertFailsWith<org.xml.sax.SAXException> {
            schema.newValidator().validate(StreamSource(wrong.reader()))
        }
    }

    @Test
    fun `the GeoJSON has a line for each part, and a point where there is no line`() =
        runTest {
            fill()
            val root = Json.parseToJsonElement(textOf(TrackSelection.OfOuting(walk.id), TrackFormat.GEOJSON)).jsonObject
            assertEquals(JsonPrimitive("FeatureCollection"), root["type"])
            val features = root.getValue("features").jsonArray.map { it.jsonObject }
            val shapes = features.map { it.getValue("geometry").jsonObject }
            assertEquals(listOf("LineString", "LineString", "Point"), shapes.map { it["type"].text() })
            assertEquals(
                "[-4.0E-7,42.6315]",
                shapes[0]
                    .getValue("coordinates")
                    .jsonArray
                    .first()
                    .toString(),
            )
            val properties = features.map { it.getValue("properties").jsonObject }
            assertEquals(listOf(luna.name, luna.name, nusta.name), properties.map { it["name"].text() })
            assertEquals("#E07A5F", properties.first()["stroke"].text())
            val second = properties[1].getValue("coordinateProperties").jsonObject
            assertEquals(3, second.getValue("times").jsonArray.size)
            assertEquals("[57,58,59]", second["altitudesM"].toString())
            assertEquals("2026-01-01T11:02:00Z", properties[1]["end"].text())
            assertFalse("altitudesM" in properties[2].getValue("coordinateProperties").jsonObject)
        }

    @Test
    fun `a part of an outing only has the positions of then`() =
        runTest {
            fill()
            val part = Samples.START + 2.minutes..Samples.START + 60.minutes
            val rows = textOf(TrackSelection.OfOuting(walk.id, part = part), TrackFormat.CSV).split("\r\n")
            val times = rows.drop(1).dropLast(1).map { it.substringAfter('T').take(5) }
            assertEquals(listOf("10:02", "10:03", "11:00", "10:05"), times)
        }

    @Test
    fun `an altitude that is missing leaves its place`() =
        runTest {
            fill()
            positions.ingest(fix(4).copy(altitudeM = null, outingId = walk.id))
            val text = textOf(TrackSelection.OfOuting(walk.id, luna.id), TrackFormat.GEOJSON)
            val first =
                Json
                    .parseToJsonElement(text)
                    .jsonObject
                    .getValue("features")
                    .jsonArray
                    .first()
                    .jsonObject
            val details =
                first
                    .getValue("properties")
                    .jsonObject
                    .getValue("coordinateProperties")
                    .jsonObject
            assertEquals(JsonNull, details.getValue("altitudesM").jsonArray.last())
        }

    @Test
    fun `the CSV has every position of the animal, also the wrong ones`() =
        runTest {
            fill()
            positions.ingest(
                fix(6_001).copy(satellitesInView = 9, precisionBits = 32, reception = Reception(-7.25f, -101, 2)),
            )
            val rows = textOf(TrackSelection.OfAnimal(luna.id), TrackFormat.CSV).split("\r\n").dropLast(1)
            assertEquals(
                "animal,node,outing,time,received,latitude,longitude,altitude_m,pdop,satellites_in_view," +
                    "precision_bits,snr_db,rssi_dbm,hops,source,time_approximate,in_track",
                rows.first(),
            )
            assertEquals(1 + 10, rows.size)
            assertEquals(
                "'Luna <3 & ''Co''',!a1b2c3d4,'Peña, by night',".replace('\'', '"') +
                    "2026-01-01T10:00:00Z,2026-01-01T10:00:00Z,42.6315000,-0.0000004,-3,1.5,,,,,,radio,false,true",
                rows[1],
            )
            assertEquals(1, rows.count { it.endsWith(",false") })
            assertTrue(rows.last().endsWith("1.5,9,32,-7.25,-101,2,radio,false,true"), rows.last())
            assertTrue(",!a1b2c3d4,,2026-01-05T" in rows.last(), "Without an outing")
        }

    @Test
    fun `there can be nothing to save`() =
        runTest {
            fill()
            subjects.save(Samples.subject("Kira"))
            val empty = export.read(TrackSelection.OfAnimal(SubjectId("Kira"))).getOrNull()
            assertTrue(TrackFormat.entries.all { empty!!.isEmpty(it) })
            // Only positions that can not be.
            positions.ingest(fix(50, SubjectId("Kira")).copy(pdop = 90.0))
            val bad = export.read(TrackSelection.OfAnimal(SubjectId("Kira"))).getOrNull()
            assertEquals(listOf(true, true, false), TrackFormat.entries.map { bad!!.isEmpty(it) })
            assertIs<AppError.NotFound>((export.read(TrackSelection.OfAnimal(SubjectId("x"))) as AppResult.Err).error)
            assertIs<AppError.NotFound>((export.read(TrackSelection.OfOuting(OutingId("x"))) as AppResult.Err).error)
        }

    private fun Any?.text() = (this as JsonPrimitive).content
}
