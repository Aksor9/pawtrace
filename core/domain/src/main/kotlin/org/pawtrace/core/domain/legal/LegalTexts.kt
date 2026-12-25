package org.pawtrace.core.domain.legal

import org.pawtrace.core.common.AppResult

/** Something that is inside the app and that others made (SDD §15.4). */
public data class ThirdPartyWork(
    public val name: String,
    /** `null` if it has none, like a font. */
    public val version: String?,
    /** Their short names, like "Apache-2.0", because it can have parts from others. */
    public val licenses: List<String>,
    /** What [LegalTexts.read] needs to give its license, with its authors if the license asks for them. */
    public val text: String,
)

/** The licenses that the app carries, so that they can be read without a network (RNF-LEGAL-01). */
public interface LegalTexts {
    /** That of the app itself, for [read]. */
    public val appLicense: String

    /** By their names. */
    public suspend fun works(): AppResult<List<ThirdPartyWork>>

    public suspend fun read(text: String): AppResult<String>
}
