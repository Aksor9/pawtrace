package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Setting

public class InMemorySettingsRepository(
    initial: AppSettings = AppSettings.DEFAULT,
) : SettingsRepository {
    private val current = MutableStateFlow(initial)

    override val settings: Flow<AppSettings> = current

    override suspend fun <T : Any> set(
        setting: Setting<T>,
        value: T,
    ): AppResult<Unit> = current.value.with(setting, value).map { current.value = it }

    override suspend fun reset(setting: Setting<*>): AppResult<Unit> {
        current.update { it.reset(setting) }
        return DONE
    }

    override suspend fun update(change: (AppSettings) -> AppSettings): AppResult<Unit> {
        current.update(change)
        return DONE
    }
}
