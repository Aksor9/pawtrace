package org.pawtrace.core.database

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver
import org.pawtrace.core.database.repository.RoomAlertRepository
import org.pawtrace.core.database.repository.RoomGatewayRepository
import org.pawtrace.core.database.repository.RoomMapRegionStore
import org.pawtrace.core.database.repository.RoomNodeRepository
import org.pawtrace.core.database.repository.RoomOutingRepository
import org.pawtrace.core.database.repository.RoomPositionRepository
import org.pawtrace.core.database.repository.RoomSubjectRepository
import org.pawtrace.core.database.repository.RoomTelemetryRepository
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.repository.TelemetryRepository
import kotlin.coroutines.CoroutineContext

/** The ports that the database implements. Nothing else of this module is visible outside. */
class PawTraceStorage internal constructor(
    private val database: PawTraceDatabase,
    io: CoroutineContext,
) : AutoCloseable {
    val subjects: SubjectRepository = RoomSubjectRepository(database)
    val nodes: NodeRepository = RoomNodeRepository(database)
    val positions: PositionRepository = RoomPositionRepository(database)
    val telemetry: TelemetryRepository = RoomTelemetryRepository(database)
    val outings: OutingRepository = RoomOutingRepository(database)
    val alerts: AlertRepository = RoomAlertRepository(database)
    val regions: MapRegionStore = RoomMapRegionStore(database, io)
    val gateways: GatewayRepository = RoomGatewayRepository(database)

    /** Nobody can be reading or writing any more. */
    override fun close() = database.close()

    companion object {
        private const val FILE_NAME = "pawtrace.db"

        /** Opens the database of the app. Call it once per process. */
        fun open(
            context: Context,
            io: CoroutineContext,
        ): PawTraceStorage = PawTraceStorage(database(context, io), io)

        /** An empty database that is gone when it is closed, so that what is simulated never touches what is real. */
        fun openInMemory(
            context: Context,
            io: CoroutineContext,
        ): PawTraceStorage {
            val database =
                Room
                    .inMemoryDatabaseBuilder(context, PawTraceDatabase::class.java)
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(io)
                    .build()
            return PawTraceStorage(database, io)
        }

        internal fun database(
            context: Context,
            io: CoroutineContext,
        ): PawTraceDatabase =
            Room
                .databaseBuilder(context, PawTraceDatabase::class.java, FILE_NAME)
                .setDriver(AndroidSQLiteDriver())
                // Readers do not wait for the writer, and a commit survives the death of the app.
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .setQueryCoroutineContext(io)
                .build()
    }
}
