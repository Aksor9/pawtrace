package org.pawtrace.core.domain.tracking

import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

class SubjectTracksTest {
    private val clock = FakeClock(Samples.START + 40.minutes)
    private val subjects = InMemorySubjectRepository()
    private val positions = InMemoryPositionRepository()
    private val settings = InMemorySettingsRepository()
    private val all = SubjectTracks(subjects, positions, settings, clock)
    private val tracks = all.tracks
    private val luna = Samples.subject("Luna")

    /** It goes 100 m each minute, turning 30° each time. */
    private fun placeAt(minute: Int): LatLonE7 =
        (0 until minute).fold(Samples.PLACE) { place, step -> Geodesy.destination(place, 30.0 * step, 100.0) }

    private suspend fun lunaWalks(vararg minutes: Int) {
        subjects.saveSpecies(Samples.DOG)
        subjects.save(luna)
        minutes.forEach { minute ->
            val fix = Samples.fix(minute, subject = luna.id, packetId = minute.toLong())
            positions.ingest(fix.copy(position = placeAt(minute)))
        }
    }

    @Test
    fun `it has the last half hour, oldest first`() =
        runTest {
            lunaWalks(5, 9, 10, 25, 40)
            val expected = listOf(10, 25, 40).map(::placeAt)
            assertEquals(mapOf(luna.id to expected), tracks.first())
            assertEquals(expected, all.of(luna.id).first())
        }

    @Test
    fun `the old end disappears while the animal goes on`() =
        runTest {
            lunaWalks(10, 25)
            tracks.test {
                assertEquals(listOf(10, 25).map(::placeAt), awaitItem()[luna.id])
                clock.advanceBy(1.minutes)
                lunaWalks(41)
                assertEquals(listOf(25, 41).map(::placeAt), expectMostRecentItem()[luna.id])
            }
        }

    @Test
    fun `the user can turn them off`() =
        runTest {
            lunaWalks(10, 25)
            settings.set(Defaults.POS_TRACK_DURATION_MIN, 0)
            assertEquals(emptyMap(), tracks.first())
            assertEquals(emptyList(), all.of(luna.id).first())
        }

    /** RF-ANI-05. */
    @Test
    fun `an archived animal has no track on the map`() =
        runTest {
            lunaWalks(10, 25)
            subjects.save(luna.copy(archived = true))
            assertEquals(emptyMap(), tracks.first())
        }

    @Test
    fun `points that change nothing are not drawn`() =
        runTest {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(luna)
            val line = List(5) { Geodesy.destination(Samples.PLACE, 90.0, 100.0 * it) }
            line.forEachIndexed { minute, place ->
                positions.ingest(
                    Samples.fix(20 + minute, subject = luna.id, packetId = minute.toLong()).copy(position = place),
                )
            }
            assertEquals(listOf(line.first(), line.last()), tracks.first()[luna.id])
        }

    @Test
    fun `without animals there is nothing`() =
        runTest {
            assertEquals(emptyMap(), tracks.first())
        }
}
