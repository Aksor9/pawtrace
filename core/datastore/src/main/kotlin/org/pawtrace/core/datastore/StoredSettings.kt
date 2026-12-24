package org.pawtrace.core.datastore

import kotlinx.serialization.Serializable

/** The file of settings: only the values that the user changed, as text. */
@Serializable
internal data class StoredSettings(
    val version: Int,
    val values: Map<String, String> = emptyMap(),
)

/**
 * Brings the settings of an older version of the app up to date.
 *
 * @param steps the change from each version to the next one: the first step goes from version 1 to 2.
 *   A new setting needs no step, and neither does one that disappears. A step is for one that is renamed
 *   or changes its meaning.
 */
internal class SettingsMigration(
    private val steps: List<(Map<String, String>) -> Map<String, String>> = emptyList(),
) {
    val currentVersion: Int = steps.size + 1

    /** Settings of a later version stay as they are: what this one does not know is ignored when reading. */
    fun migrate(stored: StoredSettings): StoredSettings {
        if (stored.version >= currentVersion) return stored
        val values =
            steps
                .drop(
                    (stored.version - 1).coerceAtLeast(0),
                ).fold(stored.values) { values, step -> step(values) }
        return StoredSettings(currentVersion, values)
    }
}
