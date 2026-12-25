package org.pawtrace.app.language

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.R
import org.pawtrace.core.designsystem.format.monthText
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
        val app = context.inAppLanguage()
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
        val app = context.inAppLanguage()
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
            for (tag in listOf("es", "en", "")) {
                settings.set(Defaults.UI_LANGUAGE, tag)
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
            for (tag in listOf("es", "")) {
                settings.set(Defaults.UI_LANGUAGE, tag)
                runCurrent()
                assertEquals(tag, manager.applicationLocales.toLanguageTags())
                assertEquals(listOf("", ""), listOf(language.current.value, context.savedLanguage))
            }
            assertEquals(context, context.inAppLanguage())
        }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `what the user chooses in the settings of the phone changes those of the app`() =
        runTest {
            val manager = context.getSystemService(LocaleManager::class.java)
            settings.set(Defaults.UI_LANGUAGE, "en")
            val language = start()
            for (tag in listOf("es", "")) {
                manager.applicationLocales = LocaleList.forLanguageTags(tag)
                language.followPhone()
                runCurrent()
                assertEquals(tag, settings.settings.first()[Defaults.UI_LANGUAGE])
                assertEquals(tag, manager.applicationLocales.toLanguageTags())
            }
        }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `what the user chose while the app was closed wins too`() =
        runTest {
            settings.set(Defaults.UI_LANGUAGE, "en")
            context.languageGiven = "en"
            context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags("es")
            start()
            assertEquals("es", settings.settings.first()[Defaults.UI_LANGUAGE])
        }

    /** The language of the version before is only in the settings. */
    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `a phone that moves to version 13 keeps the language of the app`() =
        runTest {
            settings.set(Defaults.UI_LANGUAGE, "es")
            context.savedLanguage = "es"
            start()
            assertEquals("es", settings.settings.first()[Defaults.UI_LANGUAGE])
            assertEquals("es", context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())
        }
}
