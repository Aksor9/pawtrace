package org.pawtrace.app.language

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.R
import org.pawtrace.core.designsystem.format.monthText
import org.pawtrace.core.domain.settings.AppLanguage
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class LanguageSwitchTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = InMemorySettingsRepository()
    private val january = LocalDate.of(2026, 1, 1)

    private fun TestScope.start() =
        LanguageSwitch(context, settings, backgroundScope).also {
            it.start()
            runCurrent()
        }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R])
    fun `an old Android finds the texts in the language of the app`() {
        val app = LanguageContext(context)
        assertEquals("Animals", app.getString(R.string.tab_animals))
        context.savedLanguage = "es"
        assertEquals("Animales", app.getString(R.string.tab_animals))
        assertEquals("Enero de 2026", app.monthText(january))
        context.savedLanguage = ""
        assertEquals("Animals", app.getString(R.string.tab_animals))
        assertEquals("January 2026", app.monthText(january))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R])
    fun `another language keeps the text size and follows the rotation`() {
        RuntimeEnvironment.setFontScale(2f)
        context.savedLanguage = "es"
        val app = LanguageContext(context)
        assertEquals(2f, app.resources.configuration.fontScale)
        RuntimeEnvironment.setQualifiers("+land")
        assertEquals(context.resources.configuration.orientation, app.resources.configuration.orientation)
        assertEquals("Animales", app.getString(R.string.tab_animals))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R])
    fun `on an old Android the open screens start again`() =
        runTest {
            val language = start()
            for ((chosen, tag) in listOf(AppLanguage.ES to "es", AppLanguage.EN to "en", AppLanguage.SYSTEM to "")) {
                settings.set(Defaults.UI_LANGUAGE, chosen)
                runCurrent()
                assertEquals(listOf(tag, tag), listOf(language.current.value, context.savedLanguage))
            }
        }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `since version 13 it is Android that changes the language`() =
        runTest {
            val manager = context.getSystemService(LocaleManager::class.java)
            val language = start()
            for ((chosen, tag) in listOf(AppLanguage.ES to "es", AppLanguage.SYSTEM to "")) {
                settings.set(Defaults.UI_LANGUAGE, chosen)
                runCurrent()
                assertEquals(tag, manager.applicationLocales.toLanguageTags())
                assertEquals(listOf("", ""), listOf(language.current.value, context.savedLanguage))
            }
            assertEquals(context, context.inAppLanguage())
        }
}
