package org.pawtrace.core.domain.settings

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult

/**
 * An immutable set of values for every [Setting]. It holds only what the user changed, so that the
 * rest follows the defaults of the installed version.
 */
public class AppSettings private constructor(
    private val changed: Map<Setting<*>, Any>,
) {
    /** The value of [setting]: always valid. */
    public operator fun <T : Any> get(setting: Setting<T>): T {
        @Suppress("UNCHECKED_CAST") // `with` stores each value under a setting of its own type.
        return changed[setting] as T? ?: setting.default
    }

    public fun isChanged(setting: Setting<*>): Boolean = setting in changed

    /** A copy with a new value, or [AppError.InvalidInput] if the setting does not accept it. */
    public fun <T : Any> with(
        setting: Setting<T>,
        value: T,
    ): AppResult<AppSettings> =
        if (setting.accepts(value)) {
            AppResult.Ok(AppSettings(changed + (setting to value)))
        } else {
            AppResult.Err(AppError.InvalidInput(setting.key))
        }

    /** A copy in which [setting] follows its default again. */
    public fun reset(setting: Setting<*>): AppSettings = AppSettings(changed - setting)

    /** What the user changed, as text by key. */
    public fun encode(): Map<String, String> = changed.keys.associate { it.key to textOf(it) }

    /** The value of [setting], as [Setting.decode] reads it. */
    public fun <T : Any> textOf(setting: Setting<T>): String = setting.encode(get(setting))

    override fun equals(other: Any?): Boolean = other is AppSettings && changed == other.changed

    override fun hashCode(): Int = changed.hashCode()

    override fun toString(): String = "AppSettings(${encode()})"

    public companion object {
        /** Nothing changed. */
        public val DEFAULT: AppSettings = AppSettings(emptyMap())

        /**
         * Reads what [encode] wrote. Unknown keys and values that are no longer valid are ignored, so
         * that data from another version of the app never prevents it from starting.
         */
        public fun decode(values: Map<String, String>): AppSettings {
            val changed = mutableMapOf<Setting<*>, Any>()
            values.forEach { (key, text) ->
                val setting = SettingsSchema.find(key) ?: return@forEach
                setting.decode(text)?.let { changed[setting] = it }
            }
            return AppSettings(changed)
        }
    }
}
