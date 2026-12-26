package org.pawtrace.core.database

import androidx.room3.executeSQL
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/**
 * What the map reads, with a million positions stored (RNF-PERF-04). A computer is several times faster than a phone,
 * so the 50 ms of the design say little here. Each read also has to be much faster than going through the whole table
 * in the same computer, however fast or busy it is.
 */
@RunWith(AndroidJUnit4::class)
class LargeHistoryTest {
    private val database = inMemoryDatabase()
    private val storage = database.storage()
    private val interval = 30.seconds
    private val end = Samples.START + interval * (POSITIONS / ANIMALS)

    /** Each animal takes its turn, for more than three days, in outings of four hours. */
    @Before
    fun fill() =
        runBlocking {
            storage.subjects.saveSpecies(Samples.DOG)
            val start = Samples.START.toEpochMilliseconds()
            val time = "$start + i / $ANIMALS * ${interval.inWholeMilliseconds}"
            listOf(
                numbers(ANIMALS) + "INSERT INTO node (nodeNum, hidden) SELECT i, 0 FROM numbers",
                numbers(ANIMALS) + "INSERT INTO subject (id, name, speciesId, colorArgb, iconKey, notes, " +
                    "identification, archived) SELECT 'animal-' || i, 'Animal ' || i, '${Samples.DOG.id.value}', " +
                    "0, 'dog', '', '', 0 FROM numbers",
                numbers(OUTINGS) + "INSERT INTO outing (id, name, startedAt, endedAt, notes) " +
                    "SELECT 'outing-' || i, 'Outing', $start, $start, '' FROM numbers",
                numbers(POSITIONS) + "INSERT INTO position_fix (id, nodeNum, subjectId, outingId, latE7, lonE7, " +
                    "fixTime, rxTime, timeApproximate, source, packetId, dedupKey) " +
                    "SELECT i + 1, i % $ANIMALS, 'animal-' || (i % $ANIMALS), 'outing-' || (i / $PER_OUTING), " +
                    "426000000 + i % 5000, 6000000 + i % 7000, $time, $time, 0, 'RADIO', i, 'packet:' || i " +
                    "FROM numbers",
            ).forEach { sql -> database.useWriterConnection { it.executeSQL(sql) } }
        }

    @After
    fun close() = storage.close()

    private fun numbers(count: Int) =
        "WITH RECURSIVE numbers(i) AS (SELECT 0 UNION ALL SELECT i + 1 FROM numbers WHERE i < ${count - 1}) "

    private suspend fun readEverything() =
        database.useReaderConnection { connection ->
            connection.usePrepared("SELECT count(*) FROM position_fix WHERE latE7 < 0") { it.step() }
        }

    /**
     * The best time of each one. They take turns, because the computer does other things too: a pause while one is
     * measured would spoil all its times.
     */
    private suspend fun bestTimes(reads: Map<String, suspend () -> Unit>): Map<String, Duration> =
        List(TURNS) { reads.mapValues { (_, read) -> measureTime { read() } } }
            .reduce { best, turn -> best.mapValues { (name, time) -> minOf(time, turn.getValue(name)) } }

    @Test
    fun `what the map reads does not depend on the size of the history`() =
        runBlocking {
            val positions = database.positions()
            val tracks = database.tracks()
            val since = end - 30.minutes
            assertEquals(ANIMALS, positions.observeLatest().first().size)
            assertEquals(PER_HOUR / 2, tracks.observeTrack(ANIMAL, since).first().size)
            val times =
                bestTimes(
                    mapOf(
                        EVERYTHING to { readEverything() },
                        "the last of each animal" to { positions.observeLatest().first() },
                        "the last of each node" to { positions.observeLatestByNode().first() },
                        "the last of a node" to { positions.observeLatestOf(NODE).first() },
                        "the track of an animal" to { tracks.observeTrack(ANIMAL, since).first() },
                        "the last of the outing" to { tracks.observeLastOf(LAST_OUTING).first() },
                        "the new ones of the outing" to { tracks.ofOuting(LAST_OUTING, after = POSITIONS - 10L) },
                    ),
                )
            val limit = minOf(LIMIT, times.getValue(EVERYTHING) / MUCH_FASTER)
            assertTrue((times - EVERYTHING).values.all { it < limit }, "They should take less than $limit: $times")
        }

    private companion object {
        const val POSITIONS = 1_000_000
        const val ANIMALS = 100
        const val PER_HOUR = 120
        const val PER_OUTING = ANIMALS * PER_HOUR * 4
        const val OUTINGS = (POSITIONS - 1) / PER_OUTING + 1
        const val ANIMAL = "animal-7"
        const val NODE = 7L
        const val LAST_OUTING = "outing-${OUTINGS - 1}"
        const val EVERYTHING = "the whole table"
        const val TURNS = 20
        const val MUCH_FASTER = 4
        val LIMIT = 50.milliseconds
    }
}
