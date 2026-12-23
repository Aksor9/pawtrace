package org.pawtrace.core.common

/**
 * An expected failure, as a value.
 *
 * [code] is stable: it appears in logs, diagnostics and issues, so never rename or reuse one.
 * Each area adds its own errors here, in the task that first needs them.
 */
public sealed class AppError(
    public val code: String,
    public val suggestedAction: SuggestedAction,
) {
    /** Key of the localized message; the UI maps it to a string resource. */
    public val messageKey: String
        get() = "error_" + code.lowercase().replace('-', '_')

    /** There is no connection with a gateway. */
    public data object NotConnected : AppError("CON-001", SuggestedAction.CONNECT_GATEWAY)

    /** An operation did not finish in its configured time. */
    public data class Timeout(
        public val operation: String,
    ) : AppError("GEN-001", SuggestedAction.RETRY)

    /** A value is outside what the app accepts. */
    public data class InvalidInput(
        public val field: String,
    ) : AppError("GEN-002", SuggestedAction.FIX_INPUT)

    /** Local data could not be read or written. */
    public data class Storage(
        public val operation: String,
    ) : AppError("STO-001", SuggestedAction.RETRY)

    /** Anything not anticipated. [type] is the exception class only: messages may contain secrets. */
    public data class Unexpected(
        public val type: String,
    ) : AppError("GEN-999", SuggestedAction.REPORT)
}

/** What the UI offers the user next to the message. */
public enum class SuggestedAction {
    RETRY,
    CONNECT_GATEWAY,
    FIX_INPUT,
    REPORT,
}
