package org.pawtrace.core.datastore

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Setting
import java.io.File
import java.io.IOException

/** Settings in a JSON file. If it can not be read, the app works with the defaults. */
class DataStoreSettingsRepository internal constructor(
    private val store: DataStore<StoredSettings>,
    private val logger: Logger,
) : SettingsRepository {
    override val settings: Flow<AppSettings> =
        store.data
            .map { AppSettings.decode(it.values) }
            .catch { cause ->
                if (cause !is IOException) throw cause
                logger.log(LogLevel.ERROR, TAG, "Could not read the settings", cause)
                emit(AppSettings.DEFAULT)
            }.distinctUntilChanged()

    override suspend fun <T : Any> set(
        setting: Setting<T>,
        value: T,
    ): AppResult<Unit> =
        // Checked first, because the transaction can not return an error.
        AppSettings.DEFAULT.with(setting, value).flatMap {
            update { current -> current.with(setting, value).getOrNull() ?: current }
        }

    override suspend fun reset(setting: Setting<*>): AppResult<Unit> = update { it.reset(setting) }

    override suspend fun update(change: (AppSettings) -> AppSettings): AppResult<Unit> =
        try {
            store.updateData { stored ->
                val before = AppSettings.decode(stored.values)
                // What this version does not understand stays there, for the next one.
                val others = stored.values - before.encode().keys
                stored.copy(values = others + change(before).encode())
            }
            AppResult.Ok(Unit)
        } catch (e: IOException) {
            logger.log(LogLevel.ERROR, TAG, "Could not write the settings", e)
            AppResult.Err(AppError.Storage("save settings"))
        }

    companion object {
        private const val TAG = "settings"

        /** Named in the backup rules of the app. */
        private const val FILE_NAME = "settings.json"

        /** Opens the settings of the app. Call it once per process. */
        fun open(
            context: Context,
            scope: CoroutineScope,
            logger: Logger,
        ): DataStoreSettingsRepository {
            val file = File(context.filesDir, FILE_NAME)
            return DataStoreSettingsRepository(store(file, scope, SettingsMigration(), logger), logger)
        }

        internal fun store(
            file: File,
            scope: CoroutineScope,
            migration: SettingsMigration,
            logger: Logger,
        ): DataStore<StoredSettings> {
            val empty = StoredSettings(migration.currentVersion)
            return DataStoreFactory.create(
                serializer = JsonSerializer(StoredSettings.serializer(), empty),
                corruptionHandler =
                    ReplaceFileCorruptionHandler {
                        logger.log(LogLevel.ERROR, TAG, "The settings were damaged and are now the defaults")
                        empty
                    },
                migrations = listOf(migration.asDataMigration()),
                scope = scope,
                produceFile = { file },
            )
        }

        private fun SettingsMigration.asDataMigration() =
            object : DataMigration<StoredSettings> {
                override suspend fun shouldMigrate(currentData: StoredSettings) = currentData.version < currentVersion

                override suspend fun migrate(currentData: StoredSettings) = this@asDataMigration.migrate(currentData)

                override suspend fun cleanUp() = Unit
            }
    }
}
