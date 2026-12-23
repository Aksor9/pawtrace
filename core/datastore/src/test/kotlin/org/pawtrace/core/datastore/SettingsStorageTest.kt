package org.pawtrace.core.datastore

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.testing.contract.SettingsRepositoryContract
import java.io.File
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class SettingsStorageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val logged = mutableListOf<String>()
    private val logger = MaskingLogger(SecretMasker()) { record -> logged += record.message }

    private fun TestScope.repository(
        file: File,
        migration: SettingsMigration = SettingsMigration(),
    ) = DataStoreSettingsRepository(DataStoreSettingsRepository.store(file, backgroundScope, migration, logger), logger)

    /** Opens the file, uses it and closes it, as one life of the process. */
    private suspend fun <T> TestScope.process(
        file: File,
        migration: SettingsMigration = SettingsMigration(),
        use: suspend (DataStoreSettingsRepository) -> T,
    ): T {
        val scope = CoroutineScope(backgroundScope.coroutineContext + Job(backgroundScope.coroutineContext.job))
        val store = DataStoreSettingsRepository.store(file, scope, migration, logger)
        return use(DataStoreSettingsRepository(store, logger)).also { scope.coroutineContext.job.cancelAndJoin() }
    }

    @Test
    fun `meets the contract`() {
        SettingsRepositoryContract.cases { repository(File(folder.newFolder(), "settings.json")) }.forEach { it.run() }
    }

    @Test
    fun `settings are still there after a restart`() =
        runTest {
            val file = File(folder.root, "settings.json")
            process(file) { it.set(Defaults.UI_THEME, ThemeMode.NIGHT) }
            assertEquals("""{"version":1,"values":{"ui.theme":"NIGHT"}}""", file.readText())
            assertEquals(ThemeMode.NIGHT, process(file) { it.settings.first() }[Defaults.UI_THEME])
        }

    @Test
    fun `older settings are migrated step by step`() =
        runTest {
            val file = File(folder.root, "settings.json")
            file.writeText("""{"version":2,"values":{"theme":"NIGHT"}}""")
            val migration =
                SettingsMigration(
                    listOf(
                        { error("Version 1 is already behind") },
                        { values -> values.mapKeys { (key, _) -> "ui.$key" } },
                    ),
                )
            assertEquals(ThemeMode.NIGHT, process(file, migration) { it.settings.first() }[Defaults.UI_THEME])
            assertEquals("""{"version":3,"values":{"ui.theme":"NIGHT"}}""", file.readText())
        }

    @Test
    fun `what a later version wrote does not prevent the app from starting`() =
        runTest {
            val file = File(folder.root, "settings.json")
            file.writeText("""{"version":9,"new":true,"values":{"ui.theme":"NIGHT","ui.hologram":"ON"}}""")
            assertEquals(mapOf("ui.theme" to "NIGHT"), process(file) { it.settings.first() }.encode())
        }

    @Test
    fun `a corrupt file gives the defaults and can be used again`() =
        runTest {
            val file = File(folder.root, "settings.json")
            file.writeText("""{"version":""")
            process(file) {
                assertEquals(AppSettings.DEFAULT, it.settings.first())
                assertEquals(AppResult.Ok(Unit), it.set(Defaults.POS_UERE_M, 8))
                assertEquals(8, it.settings.first()[Defaults.POS_UERE_M])
            }
            assertEquals(listOf("The settings were damaged and are now the defaults"), logged)
        }

    @Test
    fun `an unreadable file is an error, not an exception`() =
        runTest {
            // A directory in the place of the file.
            val file = folder.newFolder("settings.json")
            process(file) {
                assertEquals(AppSettings.DEFAULT, it.settings.first())
                assertEquals(AppResult.Err(AppError.Storage("save settings")), it.set(Defaults.POS_UERE_M, 8))
            }
            assertEquals(listOf("Could not read the settings", "Could not write the settings"), logged)
        }

    @Test
    fun `the app keeps its settings where the backup rules expect them`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            DataStoreSettingsRepository.open(context, backgroundScope, logger).set(Defaults.POS_UERE_M, 8)
            assertEquals(
                """{"version":1,"values":{"pos.uereM":"8"}}""",
                File(context.filesDir, "settings.json").readText(),
            )
        }
}
