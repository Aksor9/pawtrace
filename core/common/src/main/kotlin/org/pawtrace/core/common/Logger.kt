package org.pawtrace.core.common

public enum class LogLevel { DEBUG, INFO, WARN, ERROR }

/** Structured logging. Implementations must mask registered secrets; see [MaskingLogger]. */
public interface Logger {
    public fun log(
        level: LogLevel,
        tag: String,
        message: String,
        throwable: Throwable? = null,
    )
}

/** One line, already masked. The throwable is text because its message could carry a secret. */
public data class LogRecord(
    public val level: LogLevel,
    public val tag: String,
    public val message: String,
    public val stackTrace: String?,
)

/** Where masked records end up. */
public fun interface LogSink {
    public fun write(record: LogRecord)
}

/** The only way to reach a [LogSink]: every text goes through [secrets] first. */
public class MaskingLogger(
    private val secrets: SecretMasker,
    private val sink: LogSink,
) : Logger {
    override fun log(
        level: LogLevel,
        tag: String,
        message: String,
        throwable: Throwable?,
    ) {
        sink.write(
            LogRecord(
                level = level,
                tag = secrets.mask(tag),
                message = secrets.mask(message),
                stackTrace = throwable?.stackTraceToString()?.let(secrets::mask),
            ),
        )
    }
}
