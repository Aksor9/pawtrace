package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Setting

/** The settings of the app: the only source of every parameter of SDD Appendix A. */
public interface SettingsRepository {
    /** The current settings, and then each change. */
    public val settings: Flow<AppSettings>

    /** Fails with [AppError.InvalidInput] if the setting does not accept the value. */
    public suspend fun <T : Any> set(
        setting: Setting<T>,
        value: T,
    ): AppResult<Unit>

    /** Goes back to the default. */
    public suspend fun reset(setting: Setting<*>): AppResult<Unit>

    /** Changes several at once, or none if it fails. */
    public suspend fun update(change: (AppSettings) -> AppSettings): AppResult<Unit>
}
