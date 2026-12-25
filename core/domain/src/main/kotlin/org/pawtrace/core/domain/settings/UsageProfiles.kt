package org.pawtrace.core.domain.settings

import kotlinx.serialization.json.Json

/**
 * What suits each kind of use, so that nobody has to go through all the settings (RF-CFG-07). A JSON resource
 * has only what a profile does differently: the rest of [settings] goes back to the usual value.
 */
public object UsageProfiles {
    private const val RESOURCE = "/settings/usage-profiles.json"

    private val values: Map<UsageProfile, AppSettings> by lazy {
        val text = checkNotNull(javaClass.getResourceAsStream(RESOURCE)) { "Missing $RESOURCE" }
        Json
            .decodeFromString<Map<UsageProfile, Map<String, String>>>(text.use { it.readBytes().decodeToString() })
            .mapValues { (profile, wanted) ->
                AppSettings.decode(wanted).also { check(it.encode() == wanted) { "Invalid value in $profile" } }
            }
    }

    /** Those that the user can choose. */
    public val profiles: List<UsageProfile> = UsageProfile.entries - UsageProfile.CUSTOM

    /** What a profile decides. It is the same for all of them, so that nothing of the previous one stays. */
    public val settings: List<Setting<*>> by lazy {
        SettingsSchema.settings.filter { setting -> values.values.any { it.isChanged(setting) } }
    }

    /** The settings of this phone if the user chooses [profile]. [undo] goes back. */
    public fun choose(
        profile: UsageProfile,
        current: AppSettings,
    ): AppSettings =
        if (profile == current[Defaults.UI_USAGE_PROFILE]) {
            current
        } else {
            val before = AppSettings.DEFAULT.taking(settings + Defaults.UI_USAGE_PROFILE, from = current)
            val marks =
                mapOf(
                    Defaults.UI_USAGE_PROFILE.run { key to encode(profile) },
                    Defaults.UI_USAGE_PROFILE_BEFORE.key to Json.encodeToString(before.encode()),
                )
            current
                .taking(settings, from = values.getValue(profile))
                .taking(MARKS, from = AppSettings.decode(marks))
        }

    public fun canUndo(current: AppSettings): Boolean = current.isChanged(Defaults.UI_USAGE_PROFILE_BEFORE)

    /**
     * As it was before the last profile, or the same if there is nothing to undo. Only the last one can be undone,
     * and only while the user has not changed anything that it decides.
     */
    public fun undo(current: AppSettings): AppSettings {
        if (!canUndo(current)) return current
        val before = Json.decodeFromString<Map<String, String>>(current[Defaults.UI_USAGE_PROFILE_BEFORE])
        return current.taking(settings + MARKS, from = AppSettings.decode(before))
    }

    private val MARKS = listOf(Defaults.UI_USAGE_PROFILE, Defaults.UI_USAGE_PROFILE_BEFORE)
}
