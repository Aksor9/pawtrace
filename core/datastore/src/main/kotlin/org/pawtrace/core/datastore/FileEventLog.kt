package org.pawtrace.core.datastore

import android.content.Context
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.LogRecord
import org.pawtrace.core.common.LogSink
import org.pawtrace.core.domain.diagnostics.EventLog
import org.pawtrace.core.domain.diagnostics.LoggedEvent
import java.io.File
import java.io.IOException
import kotlin.time.Instant

/**
 * One event in each line of a file, so that a write that the death of the app cuts only damages the last one. It does
 * not use the database, because it also has to say what happens to it.
 */
class FileEventLog internal constructor(
    private val file: File,
    private val clock: Clock,
) : EventLog,
    LogSink {
    /** Those that are not in the file yet. */
    private val waiting = ArrayDeque<LoggedEvent>()
    private val news = Channel<Unit>(Channel.CONFLATED)
    private val stored = MutableStateFlow(emptyList<LoggedEvent>())

    /** How many lines the file has. With those that are too old, because it is not written again for each one. */
    private var lines = 0

    override val events: Flow<List<LoggedEvent>> = stored.asStateFlow()

    /** Whoever writes never waits for the file. */
    override fun write(record: LogRecord) {
        val event = LoggedEvent(clock.now(), record.shortened())
        synchronized(waiting) {
            waiting += event
            if (waiting.size > MAX_WAITING) waiting.removeFirst()
        }
        news.trySend(Unit)
    }

    /**
     * Works while it is not cancelled, and has to do it where a file can be written.
     *
     * @param limits how many events stay.
     */
    suspend fun run(limits: Flow<Int>) {
        val old = read()
        lines = old.size
        stored.value = old
        limits.collectLatest { limit ->
            flush(limit)
            for (ignored in news) flush(limit)
        }
    }

    private fun flush(limit: Int) {
        val fresh = takeWaiting()
        stored.value = (stored.value + fresh).takeLast(limit)
        try {
            if (lines + fresh.size > limit * 2) {
                val clean = File(file.path + ".new")
                clean.writeText(stored.value.toText())
                if (clean.renameTo(file)) lines = stored.value.size
            } else {
                file.appendText(fresh.toText())
                lines += fresh.size
            }
        } catch (_: IOException) {
            // There is no better place to say it. They are still in the memory.
        }
    }

    /** When there is no time for anything else, because the app is about to die. */
    fun save() {
        try {
            file.appendText(takeWaiting().toText())
        } catch (_: IOException) {
            // As above.
        }
    }

    private fun takeWaiting(): List<LoggedEvent> = synchronized(waiting) { waiting.toList().also { waiting.clear() } }

    private fun read(): List<LoggedEvent> =
        try {
            file.readLines().mapNotNull(::eventOrNull)
        } catch (_: IOException) {
            // The first time there is no file.
            emptyList()
        }

    companion object {
        private const val FILE_NAME = "events.jsonl"

        /** Of an app that fails again and again before it can write anything. */
        private const val MAX_WAITING = 500

        /** Call it once per process. */
        fun open(
            context: Context,
            clock: Clock,
        ): FileEventLog = FileEventLog(context.noBackupFilesDir.resolve(FILE_NAME), clock)
    }
}

/** The names are short, because there are thousands. */
@Serializable
private data class StoredEvent(
    val at: Long,
    val level: LogLevel,
    val tag: String,
    val text: String,
    val trace: String? = null,
)

private fun List<LoggedEvent>.toText(): String =
    joinToString("") { (at, record) ->
        val event =
            StoredEvent(at.toEpochMilliseconds(), record.level, record.tag, record.message, record.stackTrace)
        Json.encodeToString(event) + "\n"
    }

private fun eventOrNull(line: String): LoggedEvent? =
    try {
        val event = Json.decodeFromString<StoredEvent>(line)
        val record = LogRecord(event.level, event.tag, event.text, event.trace)
        LoggedEvent(Instant.fromEpochMilliseconds(event.at), record)
    } catch (_: SerializationException) {
        null
    }

/** A trace can have a thousand lines, and the first ones say almost everything. */
private fun LogRecord.shortened() = copy(message = message.take(MAX_LENGTH), stackTrace = stackTrace?.take(MAX_LENGTH))

private const val MAX_LENGTH = 8_000
