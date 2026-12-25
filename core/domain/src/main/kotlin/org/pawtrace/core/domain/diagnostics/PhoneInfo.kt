package org.pawtrace.core.domain.diagnostics

/** What a problem can depend on. Nothing here tells one phone from another of the same model. */
public data class PhoneInfo(
    /** Version of the app. */
    public val app: String,
    /** Maker and model. */
    public val model: String,
    /** Version of Android. */
    public val system: String,
)
