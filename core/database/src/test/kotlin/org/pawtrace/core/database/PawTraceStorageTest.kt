package org.pawtrace.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class PawTraceStorageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val nala = SubjectId("nala")
    private val outing = Outing(OutingId("1"), "Morning", Samples.START, subjects = setOf(nala))

    private suspend fun <T> withStorage(test: suspend (PawTraceStorage, PawTraceDatabase) -> T): T {
        val database = inMemoryDatabase()
        return try {
            test(database.storage().withSubjects(), database)
        } finally {
            database.close()
        }
    }

    private fun alert(subject: SubjectId = nala) =
        AlertEvent(AlertEventId("1"), RuleId("leash"), Severity.WARNING, Samples.START, subject, outing.id)

    /** RF-SAL-05: the process dies in the middle of an outing. */
    @Test
    fun `everything is still there after opening the file again`() =
        runTest {
            val fix = Samples.fix(minute = 0, subject = nala).copy(outingId = outing.id)
            val first = PawTraceStorage.database(context, Dispatchers.IO)
            with(first.storage().withSubjects()) {
                assertEquals(AppResult.Ok(Unit), outings.start(outing))
                assertEquals(AppResult.Ok(true), positions.ingest(fix))
            }
            first.close()

            val second = PawTraceStorage.database(context, Dispatchers.IO)
            with(second.storage()) {
                assertEquals(outing, outings.active.first())
                assertEquals(mapOf(nala to fix), positions.latest.first())
            }
            assertEquals("wal", second.text("PRAGMA journal_mode"))
            second.close()
        }

    @Test
    fun `deleting a subject deletes its history`() =
        runTest {
            withStorage { storage, database ->
                storage.outings.start(outing)
                storage.positions.ingest(Samples.fix(minute = 0, subject = nala))
                storage.nodes.assign(nala, Samples.NODE, Samples.START)
                storage.alerts.record(alert())
                assertEquals(AppResult.Ok(Unit), storage.subjects.delete(nala))
                listOf("position_fix", "node_assignment", "alert_event", "outing_subject").forEach { table ->
                    assertEquals("0", database.text("SELECT COUNT(*) FROM $table"), table)
                }
                // The node is still there, without a subject.
                assertEquals(
                    listOf(Samples.NODE),
                    storage.nodes.nodes
                        .first()
                        .map { it.num },
                )
                assertNull(storage.nodes.subjectOf(Samples.NODE))
            }
        }

    /** RF-ANI-05. */
    @Test
    fun `archiving a subject keeps its history`() =
        runTest {
            withStorage { storage, _ ->
                val fix = Samples.fix(minute = 0, subject = nala)
                storage.positions.ingest(fix)
                storage.alerts.record(alert().copy(outingId = null))
                val subject = Samples.subject("Nala").copy(archived = true)
                assertEquals(AppResult.Ok(Unit), storage.subjects.save(subject))
                assertEquals(listOf(fix), storage.positions.track(nala, Samples.START).first())
                assertEquals(
                    1,
                    storage.alerts.events
                        .first()
                        .size,
                )
            }
        }

    @Test
    fun `deleting an outing deletes its positions and alerts, and no others`() =
        runTest {
            withStorage { storage, _ ->
                storage.outings.start(outing)
                val before = Samples.fix(minute = 0, subject = nala)
                storage.positions.ingest(before)
                storage.positions.ingest(Samples.fix(minute = 1, subject = nala).copy(outingId = outing.id))
                storage.alerts.record(alert())
                assertEquals(AppResult.Ok(Unit), storage.outings.delete(outing.id))
                assertEquals(listOf(before), storage.positions.track(nala, Samples.START).first())
                assertEquals(emptyList(), storage.alerts.events.first())
            }
        }

    @Test
    fun `a failure of the database is an error, not an exception`() =
        runTest {
            withStorage { storage, _ ->
                val unknown = SubjectId("unknown")
                assertEquals(AppResult.Err(AppError.Storage("store alert")), storage.alerts.record(alert(unknown)))
                val fix = Samples.fix(minute = 0, subject = unknown)
                assertEquals(AppResult.Err(AppError.Storage("store position")), storage.positions.ingest(fix))
                // The transaction leaves nothing behind, not even the node.
                assertEquals(emptyList(), storage.nodes.nodes.first())
            }
        }

    @Test
    fun `references to subjects that do not exist are rejected`() =
        runTest {
            withStorage { storage, _ ->
                val unknown = SubjectId("unknown")
                storage.positions.ingest(Samples.fix(minute = 0))
                val expected = AppResult.Err(AppError.NotFound("subject"))
                assertEquals(expected, storage.nodes.assign(unknown, Samples.NODE, Samples.START))
                assertEquals(expected, storage.outings.start(outing.copy(subjects = setOf(nala, unknown))))
                assertNull(storage.outings.active.first())
            }
        }

    @Test
    fun `deleting a region deletes its file`() =
        runTest {
            withStorage { storage, _ ->
                val file = folder.newFile("ordesa.pmtiles")
                val region =
                    OfflineRegion(
                        id = RegionId("1"),
                        sourceId = MapSourceId("basemap"),
                        look = MapLook(MapSourceKind.VECTOR, "© OpenStreetMap"),
                        name = "Ordesa",
                        bounds = BoundingBox(Samples.PLACE, Samples.PLACE),
                        minZoom = 0,
                        maxZoom = 14,
                        status = RegionStatus.COMPLETED,
                        filePath = file.path,
                    )
                storage.regions.save(region)
                assertEquals(AppResult.Ok(Unit), storage.regions.delete(region.id))
                assertFalse(file.exists())

                // With its new version, the old one is not needed. With other changes, it is.
                val old = folder.newFile("old.pmtiles")
                storage.regions.save(region.copy(filePath = old.path))
                storage.regions.update(region.id) { it.copy(name = "Pineta") }
                assertTrue(old.exists())
                storage.regions.update(region.id) { it.copy(filePath = file.path) }
                assertFalse(old.exists())

                // A folder with something inside can not be deleted: the region stays.
                folder.newFolder("busy").resolve("file").createNewFile()
                storage.regions.save(region.copy(filePath = folder.root.resolve("busy").path))
                assertEquals(AppResult.Err(AppError.Storage("delete region")), storage.regions.delete(region.id))
                assertEquals(
                    1,
                    storage.regions.regions
                        .first()
                        .size,
                )
            }
        }

    /** The map asks for this after each position, with months of history in the table. */
    @Test
    fun `the latest positions are found through the index`() =
        runTest {
            val database = PawTraceStorage.database(context, Dispatchers.IO)
            database.storage().withSubjects()
            database.close()
            // The driver of Room can not run EXPLAIN.
            val query = "SELECT id FROM position_fix WHERE subjectId = 'nala' ORDER BY fixTime DESC, id DESC LIMIT 1"
            val file = context.getDatabasePath("pawtrace.db").path
            val plan =
                SQLiteDatabase.openDatabase(file, null, SQLiteDatabase.OPEN_READONLY).use { raw ->
                    raw.rawQuery("EXPLAIN QUERY PLAN $query", null).use { cursor ->
                        buildList { while (cursor.moveToNext()) add(cursor.getString(DETAIL)) }
                    }
                }
            assertTrue(plan.single().contains("index_position_fix_subjectId_fixTime"), plan.toString())
        }

    private suspend fun PawTraceDatabase.text(sql: String): String =
        useReaderConnection { connection ->
            connection.usePrepared(sql) { statement ->
                statement.step()
                statement.getText(0)
            }
        }

    private companion object {
        /** Column of `EXPLAIN QUERY PLAN` with the description of each step. */
        const val DETAIL = 3
    }
}
