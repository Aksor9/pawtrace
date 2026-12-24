package org.pawtrace.core.domain.settings

/** The settings that exist, for whatever works with all of them: storage, backups and the settings screen. */
public object SettingsSchema {
    /** In the order of the settings screen. */
    public val settings: List<Setting<*>> = Defaults.all

    private val byKey = settings.associateBy { it.key }

    init {
        check(byKey.size == settings.size) { "Two settings share a key" }
    }

    /** The setting with this key, or `null` if this version of the app does not have it. */
    public fun find(key: String): Setting<*>? = byKey[key]
}
