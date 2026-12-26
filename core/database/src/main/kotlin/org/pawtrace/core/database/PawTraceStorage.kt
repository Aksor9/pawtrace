package org.pawtrace.core.database

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver
import org.pawtrace.core.database.repository.RoomActivityRepository
import org.pawtrace.core.database.repository.RoomAlertRepository
import org.pawtrace.core.database.repository.RoomCollarCopyRepository
import org.pawtrace.core.database.repository.RoomCommandRepository
import org.pawtrace.core.database.repository.RoomGatewayRepository
import org.pawtrace.core.database.repository.RoomHistoryArchive
import org.pawtrace.core.database.repository.RoomIntervalRepository
import org.pawtrace.core.database.repository.RoomMapRegionStore
import org.pawtrace.core.database.repository.RoomNodeRepository
import org.pawtrace.core.database.repository.RoomOldRecords
import org.pawtrace.core.database.repository.RoomOutingRepository
import org.pawtrace.core.database.repository.RoomPacketLog
import org.pawtrace.core.database.repository.RoomPlaceRepository
import org.pawtrace.core.database.repository.RoomPositionRepository
import org.pawtrace.core.database.repository.RoomSubjectRepository
import org.pawtrace.core.database.repository.RoomTelemetryRepository
import org.pawtrace.core.database.repository.RoomUserTrackRepository
import org.pawtrace.core.domain.diagnostics.PacketLog
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.repository.ActivityRepository
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.CollarCopyRepository
import org.pawtrace.core.domain.repository.CommandRepository
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.HistoryArchive
import org.pawtrace.core.domain.repository.IntervalRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PhotoStore
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.repository.TelemetryRepository
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.domain.retention.OldRecords
import kotlin.coroutines.CoroutineContext
import kotlin.uuid.Uuid

/** The ports that the storage implements. Nothing else of this module is visible outside. */
class PawTraceStorage internal constructor(
    private val database: PawTraceDatabase,
    val photos: PhotoStore,
    io: CoroutineContext,
    private val onClose: () -> Unit = {},
) : AutoCloseable {
    val subjects: SubjectRepository = RoomSubjectRepository(database)
    val nodes: NodeRepository = RoomNodeRepository(database)
    val collarCopies: CollarCopyRepository = RoomCollarCopyRepository(database)
    val positions: PositionRepository = RoomPositionRepository(database)
    val telemetry: TelemetryRepository = RoomTelemetryRepository(database)
    val outings: OutingRepository = RoomOutingRepository(database)
    val userTracks: UserTrackRepository = RoomUserTrackRepository(database)
    val activities: ActivityRepository = RoomActivityRepository(database)
    val history: HistoryArchive = RoomHistoryArchive(database)
    val alerts: AlertRepository = RoomAlertRepository(database)
    val regions: MapRegionStore = RoomMapRegionStore(database, io)
    val gateways: GatewayRepository = RoomGatewayRepository(database)
    val places: PlaceRepository = RoomPlaceRepository(database)
    val commands: CommandRepository = RoomCommandRepository(database)
    val intervals: IntervalRepository = RoomIntervalRepository(database)
    val packets: PacketLog = RoomPacketLog(database)
    val oldRecords: OldRecords = RoomOldRecords(database)

    /** Nobody can be reading or writing any more. */
    override fun close() {
        database.close()
        onClose()
    }

    companion object {
        private const val FILE_NAME = "pawtrace.db"
        private const val PHOTOS = "photos"

        /** Opens the database of the app. Call it once per process. */
        fun open(
            context: Context,
            io: CoroutineContext,
        ): PawTraceStorage =
            PawTraceStorage(
                database(context, io),
                PhotoFiles(context.contentResolver, context.filesDir.resolve(PHOTOS), io),
                io,
            )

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
            // Each one has its own: the previous one can still be closing.
            val folder = context.cacheDir.resolve(PHOTOS).resolve(Uuid.random().toString())
            val photos = PhotoFiles(context.contentResolver, folder, io)
            return PawTraceStorage(database, photos, io, onClose = { folder.deleteRecursively() })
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
