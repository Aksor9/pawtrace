package org.pawtrace.core.datastore

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.diagnostics.CrashReport
import org.pawtrace.core.domain.diagnostics.CrashReports
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant

/** The last failure, in a file of its own. The app writes it while it dies, so it depends on nothing else. */
class FileCrashReports internal constructor(
    private val file: File,
    private val version: String,
    private val masker: SecretMasker,
    private val clock: Clock,
    private val io: CoroutineContext,
) : CrashReports {
    /** `null` until someone reads the file. */
    private val known = MutableStateFlow<Known?>(null)

    override val last: Flow<CrashReport?> =
        known
            .filterNotNull()
            .map { it.report }
            .onStart { if (known.value == null) known.value = Known(withContext(io) { read() }) }

    override suspend fun markSeen() =
        withContext(io) {
            val seen = read()?.copy(isSeen = true) ?: return@withContext
            save(seen)
            known.value = Known(seen)
        }

    /**
     * From now on, writes down any failure before the app closes.
     *
     * @param onFailure what else has to be saved.
     */
    fun watch(onFailure: () -> Unit) {
        val android = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                save(CrashReport(clock.now(), version, masker.mask(error.stackTraceToString()).take(MAX_LENGTH)))
                onFailure()
            } finally {
                // Whatever happens here, the phone has to know the failure of the app and not that of this.
                android?.uncaughtException(thread, error)
            }
        }
    }

    private fun save(report: CrashReport) =
        try {
            file.writeText(Json.encodeToString(report.toStored()))
        } catch (_: IOException) {
            // Without room for it, it is as if there were nobody watching.
        }

    private fun read(): CrashReport? =
        try {
            Json.decodeFromString<StoredCrash>(file.readText()).toReport()
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        }

    private class Known(
        val report: CrashReport?,
    )

    companion object {
        private const val FILE_NAME = "crash.json"

        /** Of a stack that is too deep. */
        private const val MAX_LENGTH = 50_000

        /** Call it once per process. */
        fun open(
            context: Context,
            version: String,
            masker: SecretMasker,
            clock: Clock,
            io: CoroutineContext,
        ): FileCrashReports = FileCrashReports(context.noBackupFilesDir.resolve(FILE_NAME), version, masker, clock, io)
    }
}

@Serializable
private data class StoredCrash(
    val at: Long,
    val version: String,
    val trace: String,
    val isSeen: Boolean,
) {
    fun toReport() = CrashReport(Instant.fromEpochMilliseconds(at), version, trace, isSeen)
}

private fun CrashReport.toStored() = StoredCrash(at.toEpochMilliseconds(), version, stackTrace, isSeen)
