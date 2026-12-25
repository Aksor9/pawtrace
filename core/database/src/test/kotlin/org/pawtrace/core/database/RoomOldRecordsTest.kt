package org.pawtrace.core.database

import androidx.room3.useReaderConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.database.repository.RoomOldRecords
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.retention.RecordKind
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.Telemetry
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/** What is older than ten minutes after the start goes away, two at a time. */
@RunWith(AndroidJUnit4::class)
class RoomOldRecordsTest {
    private val database = inMemoryDatabase()
    private val storage = database.storage()
    private val records = RoomOldRecords(database, batch = 2)
    private val nala = SubjectId("nala")
    private val bimba = SubjectId("bimba")
    private val stray = NodeNum(9)
    private val walk = Outing(OutingId("walk"), "Walk", Samples.START, subjects = setOf(nala))

    private fun at(minute: Int) = Samples.START + minute.minutes

    @Before
    fun prepare() =
        runBlocking {
            storage.withSubjects()
            listOf(Samples.NODE, stray).forEach { storage.nodes.update(Node(it)) }
            assertEquals(AppResult.Ok(Unit), storage.outings.start(walk))
        }

    @After
    fun close() = storage.close()

    /** How many each batch deletes, until there are no more. */
    private suspend fun clean(kind: RecordKind): List<Int> =
        generateSequence { runBlocking { (records.deleteSome(kind, at(10)) as AppResult.Ok).value } }
            .takeWhile { it > 0 }
            .toList()

    private suspend fun all(sql: String): List<String> =
        database.useReaderConnection { connection ->
            connection.usePrepared(sql) { row -> buildList { while (row.step()) add(row.getText(0)) } }
        }

    @Test
    fun `positions go away, except those of an outing and the last one of each animal`() =
        runTest {
            suspend fun add(
                minute: Int,
                subject: SubjectId?,
                node: NodeNum = Samples.NODE,
                outing: OutingId? = null,
            ) {
                val fix = Samples.fix(minute, node, subject, packetId = minute.toLong()).copy(outingId = outing)
                database.positions().insertIfNew(fix.toEntity())
            }
            (0..4).forEach { add(it, nala) }
            add(5, nala, outing = walk.id)
            (12..13).forEach { add(it, nala) }
            // It has been silent since then.
            (6..7).forEach { add(it, bimba) }
            add(8, subject = null, node = stray)

            assertEquals(listOf(2, 2, 2, 1), clean(RecordKind.POSITIONS))
            assertEquals(
                listOf("5", "7", "12", "13"),
                all("SELECT packetId FROM position_fix ORDER BY packetId"),
            )
        }

    @Test
    fun `old batteries go away`() =
        runTest {
            listOf(1, 2, 9, 10, 30).forEach { storage.telemetry.add(Telemetry(Samples.NODE, at(it), it, null)) }
            assertEquals(listOf(2, 1), clean(RecordKind.TELEMETRY))
            assertEquals(listOf("10", "30"), all("SELECT batteryPct FROM telemetry ORDER BY id"))
        }

    @Test
    fun `an order that has not ended stays`() =
        runTest {
            suspend fun add(
                id: String,
                finished: Int?,
            ) = storage.commands.save(
                CommandRecord(
                    CommandRecordId(id),
                    Samples.NODE,
                    CommandType.REQUEST_POSITION,
                    CommandPriority.SEARCH,
                    at(0),
                    if (finished == null) CommandStatus.SENT else CommandStatus.ANSWERED,
                    finishedAt = finished?.let(::at),
                ),
            )
            add("old", finished = 1)
            add("waiting", finished = null)
            add("recent", finished = 11)
            assertEquals(listOf(1), clean(RecordKind.COMMANDS))
            assertEquals(listOf("recent", "waiting"), all("SELECT id FROM command_log ORDER BY id"))
        }

    @Test
    fun `an alert that goes on stays, and so do those of an outing`() =
        runTest {
            suspend fun add(
                id: String,
                resolved: Int?,
                outing: OutingId? = null,
            ) = storage.alerts.record(
                AlertEvent(
                    AlertEventId(id),
                    RuleId("leash"),
                    Severity.WARNING,
                    at(0),
                    nala,
                    outing,
                    resolvedAt = resolved?.let(::at),
                ),
            )
            add("old", resolved = 1)
            add("active", resolved = null)
            add("walk", resolved = 1, walk.id)
            add("recent", resolved = 11)
            assertEquals(listOf(1), clean(RecordKind.ALERTS))
            val left =
                storage.alerts.events
                    .first()
                    .map { it.id.value }
            assertEquals(setOf("active", "walk", "recent"), left.toSet())
        }
}
