package org.pawtrace.app.legal

import kotlinx.serialization.Serializable
import org.pawtrace.core.domain.legal.ThirdPartyWork

/** One entry of the report of [Licensee](https://github.com/cashapp/licensee). */
@Serializable
internal class Library(
    private val groupId: String,
    private val artifactId: String,
    private val version: String,
    private val name: String? = null,
    private val spdxLicenses: List<KnownLicense> = emptyList(),
    private val unknownLicenses: List<UnknownLicense> = emptyList(),
) {
    /** @param notices the files with the authors of a library, for the licenses that ask for them. */
    fun work(notices: Set<String>): ThirdPartyWork {
        val licenses = spdxLicenses.map { it.identifier } + unknownLicenses.map { LICENSE_PAGES[it.url] ?: it.url }
        val notice = "$groupId.$artifactId.txt"
        val text = if (notice in notices) "$NOTICES/$notice" else textOf(licenses.first())
        return ThirdPartyWork(name ?: artifactId, version, licenses, text)
    }
}

@Serializable
internal class KnownLicense(
    val identifier: String,
)

/** Its library gives an address that Licensee does not know. The build only allows those of [LICENSE_PAGES]. */
@Serializable
internal class UnknownLicense(
    val url: String,
)

private val LICENSE_PAGES = mapOf("https://www.gnu.org/licenses/gpl-3.0.html" to "GPL-3.0")

/** Something that is not a library. */
@Serializable
internal class OtherWork(
    private val name: String,
    private val version: String? = null,
    private val licenses: List<String>,
    private val text: String,
) {
    fun work() = ThirdPartyWork(name, version, licenses, text)
}
