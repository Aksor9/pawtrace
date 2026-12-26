package org.pawtrace.core.database

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Whoever updates the app keeps their data (SDD §10.5). */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper =
        MigrationTestHelper(
            instrumentation,
            instrumentation.targetContext.getDatabasePath("migration-test.db"),
            AndroidSQLiteDriver(),
            PawTraceDatabase::class,
        )

    @Test
    fun `from 1 to 2, an animal keeps its collar`() =
        runTest {
            val start = Samples.START.toEpochMilliseconds()
            helper.createDatabase(version = 1).use { old ->
                listOf(
                    "INSERT INTO species (id, name, iconKey) VALUES ('dog', 'Dog', 'dog')",
                    "INSERT INTO subject (id, name, speciesId, colorArgb, iconKey, notes, identification, archived) " +
                        "VALUES ('nala', 'Nala', 'dog', 0, 'dog', '', '', 0)",
                    "INSERT INTO node (nodeNum, publicKey, hidden) VALUES (7, 'b2xk', 0)",
                    "INSERT INTO node_assignment (id, subjectId, nodeNum, assignedAt) VALUES (1, 'nala', 7, $start)",
                ).forEach { old.execSQL(it) }
            }
            helper.runMigrationsAndValidate(version = 2).use { new ->
                new.prepare("SELECT subjectId, nodeNum, assignedAt, publicKey, newKey FROM node_assignment").use {
                    assertTrue(it.step())
                    assertEquals("nala", it.getText(0))
                    assertEquals(7, it.getLong(1))
                    assertEquals(start, it.getLong(2))
                    assertTrue(it.isNull(3) && it.isNull(4))
                }
            }
        }

    @Test
    fun `from 2 to 3, a map region stays`() =
        runTest {
            helper.createDatabase(version = 2).use { old ->
                old.execSQL(
                    "INSERT INTO offline_region (id, sourceId, name, southE7, westE7, northE7, eastE7, minZoom, " +
                        "maxZoom, status, filePath, sizeBytes) " +
                        "VALUES ('1', 'basemap', 'Ordesa', 1, 2, 3, 4, 0, 14, 'COMPLETED', '/maps/1', 1000)",
                )
            }
            helper.runMigrationsAndValidate(version = 3).use { new ->
                new
                    .prepare(
                        "SELECT filePath, kind, version, downloadedAt, errorCode, styleFamily FROM offline_region",
                    ).use {
                        assertTrue(it.step())
                        assertEquals("/maps/1", it.getText(0))
                        assertEquals("VECTOR", it.getText(1))
                        assertTrue((2..5).all(it::isNull))
                    }
            }
        }

    @Test
    fun `from 3 to 4, an alert stays, without what it did not store`() =
        runTest {
            val start = Samples.START.toEpochMilliseconds()
            helper.createDatabase(version = 3).use { old ->
                old.execSQL(
                    "INSERT INTO alert_event (id, ruleId, severity, triggeredAt) " +
                        "VALUES ('1', 'leash', 'WARNING', $start)",
                )
            }
            helper.runMigrationsAndValidate(version = 4).use { new ->
                new.prepare("SELECT ruleId, triggeredAt, payloadJson, snoozedUntil FROM alert_event").use {
                    assertTrue(it.step())
                    assertEquals("leash", it.getText(0))
                    assertEquals(start, it.getLong(1))
                    assertTrue((2..3).all(it::isNull))
                }
            }
        }

    @Test
    fun `from 3 to 4, an active outing goes on, without its gateway`() =
        runTest {
            val start = Samples.START.toEpochMilliseconds()
            helper.createDatabase(version = 3).use { old ->
                listOf(
                    "INSERT INTO species (id, name, iconKey) VALUES ('dog', 'Dog', 'dog')",
                    "INSERT INTO subject (id, name, speciesId, colorArgb, iconKey, notes, identification, archived) " +
                        "VALUES ('nala', 'Nala', 'dog', 0, 'dog', '', '', 0)",
                    "INSERT INTO outing (id, name, startedAt, notes) VALUES ('1', 'Ordesa', $start, '')",
                    "INSERT INTO outing_subject (outingId, subjectId) VALUES ('1', 'nala')",
                ).forEach { old.execSQL(it) }
            }
            helper.runMigrationsAndValidate(version = 4).use { new ->
                new
                    .prepare(
                        "SELECT name, startedAt, subjectId, endedAt, gatewayId, farthestM " +
                            "FROM outing JOIN outing_subject ON outingId = id",
                    ).use {
                        assertTrue(it.step())
                        assertEquals("Ordesa", it.getText(0))
                        assertEquals(start, it.getLong(1))
                        assertEquals("nala", it.getText(2))
                        assertTrue((3..5).all(it::isNull))
                    }
            }
        }

    @Test
    fun `from 4 to 5, a node stays, and it can have commands and other intervals`() =
        runTest {
            helper.createDatabase(version = 4).use { old ->
                old.execSQL("INSERT INTO node (nodeNum, longName, hidden) VALUES (7, 'Nala', 0)")
            }
            helper.runMigrationsAndValidate(version = 5).use { new ->
                new.execSQL(
                    "INSERT INTO command_log (id, nodeNum, type, priority, status, queuedAt) " +
                        "VALUES ('1', 7, 'RING', 'USER', 'QUEUED', 1)",
                )
                new.prepare("SELECT longName, sentAt FROM command_log JOIN node USING (nodeNum)").use {
                    assertTrue(it.step())
                    assertEquals("Nala", it.getText(0))
                    assertTrue(it.isNull(1))
                }
                new.execSQL(
                    "INSERT INTO tracker_interval_state (nodeNum, profile, status, requestedPositionSecs, " +
                        "requestedGpsSecs, smartBroadcast, attempts, requestedAt) " +
                        "VALUES (7, 'SEARCH', 'PENDING', 15, 5, 0, 0, 1)",
                )
            }
        }

    @Test
    fun `from 5 to 6, the app can give back the collar that it had made faster`() =
        runTest {
            helper.createDatabase(version = 5).use { old ->
                old.execSQL("INSERT INTO node (nodeNum, hidden) VALUES (7, 0), (8, 0)")
                old.execSQL(
                    "INSERT INTO tracker_interval_state (nodeNum, profile, status, requestedPositionSecs, " +
                        "requestedGpsSecs, originalPositionSecs, originalGpsSecs, smartBroadcast, attempts, " +
                        "requestedAt) VALUES (7, 'SEARCH', 'CONFIRMED', 15, 5, 60, 30, 0, 0, 1), " +
                        "(8, 'SEARCH', 'PENDING', 15, 5, NULL, NULL, 0, 0, 1)",
                )
            }
            helper.runMigrationsAndValidate(version = 6).use { new ->
                new.prepare("SELECT written FROM tracker_interval_state ORDER BY nodeNum").use {
                    assertEquals(listOf("15/5", ""), List(2) { _ -> it.step().let { _ -> it.getText(0) } })
                }
                new.execSQL(
                    "INSERT INTO owned_collar (nodeNum, ownerNum, ownerName, ownerShortName, ownerKey, " +
                        "positionSecs, gpsSecs, setUpAt) VALUES (7, 9, 'Gateway', 'Gate', 'a2V5', 120, 30, 1)",
                )
            }
        }

    @Test
    fun `from 6 to 7, an outing in progress starts to have the track of the user`() =
        runTest {
            helper.createDatabase(version = 6).use { old ->
                old.execSQL("INSERT INTO outing (id, name, startedAt, notes) VALUES ('1', 'Ordesa', 1, '')")
            }
            helper.runMigrationsAndValidate(version = 7).use { new ->
                new.execSQL("INSERT INTO user_track_point (outingId, time, latE7, lonE7) VALUES ('1', 2, 3, 4)")
                new.prepare("SELECT name, altitudeM FROM user_track_point JOIN outing ON outingId = outing.id").use {
                    assertTrue(it.step())
                    assertEquals("Ordesa", it.getText(0))
                    assertTrue(it.isNull(1))
                }
            }
        }

    @Test
    fun `from 7 to 8, a past outing stays, and its activity can be computed`() =
        runTest {
            helper.createDatabase(version = 7).use { old ->
                listOf(
                    "INSERT INTO species (id, name, iconKey) VALUES ('dog', 'Dog', 'dog')",
                    "INSERT INTO subject (id, name, speciesId, colorArgb, iconKey, notes, identification, archived) " +
                        "VALUES ('nala', 'Nala', 'dog', 0, 'dog', '', '', 0)",
                    "INSERT INTO outing (id, name, startedAt, endedAt, notes) VALUES ('1', 'Ordesa', 1, 2, 'Fog')",
                    "INSERT INTO outing_subject (outingId, subjectId, farthestM) VALUES ('1', 'nala', 812.5)",
                ).forEach { old.execSQL(it) }
            }
            helper.runMigrationsAndValidate(version = 8).use { new ->
                new
                    .prepare(
                        "SELECT name, notes, subjectId, cutFrom, cutUntil, revision, isLeftOut " +
                            "FROM outing JOIN outing_subject ON outingId = id",
                    ).use {
                        assertTrue(it.step())
                        assertEquals(listOf("Ordesa", "Fog", "nala"), (0..2).map(it::getText))
                        assertTrue((3..4).all(it::isNull))
                        assertTrue((5..6).all { column -> it.getLong(column) == 0L })
                    }
            }
        }

    @Test
    fun `from 8 to 9, the app starts to write down the packets`() =
        runTest {
            helper.createDatabase(version = 8).use { old ->
                old.execSQL("INSERT INTO outing (id, name, startedAt, notes) VALUES ('1', 'Ordesa', 1, '')")
            }
            helper.runMigrationsAndValidate(version = 9).use { new ->
                new.execSQL("INSERT INTO packet_log (at, direction, kind, sizeBytes) VALUES (1, 'SENT', 'OTHER', 4)")
                new.prepare("SELECT name, packet_log.id FROM outing, packet_log").use {
                    assertTrue(it.step())
                    assertEquals("Ordesa" to 1L, it.getText(0) to it.getLong(1))
                }
            }
        }

    @Test
    fun `from 9 to 10, the phone can write down how the Bluetooth of a collar is`() =
        runTest {
            helper.createDatabase(version = 9).use { old ->
                old.execSQL("INSERT INTO node (nodeNum, publicKey, hidden) VALUES (7, 'b2xk', 0)")
            }
            helper.runMigrationsAndValidate(version = 10).use { new ->
                new.execSQL("INSERT INTO collar_bluetooth (nodeNum, state) VALUES (7, 'OWN_PIN')")
                new.prepare("SELECT publicKey, state FROM node JOIN collar_bluetooth USING (nodeNum)").use {
                    assertTrue(it.step())
                    assertEquals("b2xk" to "OWN_PIN", it.getText(0) to it.getText(1))
                }
            }
        }

    @Test
    fun `from 10 to 11, there is a place for the copies of the collars`() =
        runTest {
            helper.createDatabase(version = 10).use { old ->
                old.execSQL("INSERT INTO node (nodeNum, publicKey, hidden) VALUES (7, 'b2xk', 0)")
                old.execSQL("INSERT INTO collar_bluetooth (nodeNum, state) VALUES (7, 'OWN_PIN')")
            }
            helper.runMigrationsAndValidate(version = 11).use { new ->
                new.execSQL("INSERT INTO collar_copy (nodeNum, savedAt, configuration) VALUES (7, 1, '{}')")
                new.prepare("SELECT state, configuration FROM collar_bluetooth JOIN collar_copy USING (nodeNum)").use {
                    assertTrue(it.step())
                    assertEquals("OWN_PIN" to "{}", it.getText(0) to it.getText(1))
                }
            }
        }
}
