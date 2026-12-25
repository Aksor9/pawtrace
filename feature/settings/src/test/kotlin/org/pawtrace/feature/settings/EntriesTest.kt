package org.pawtrace.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.toFields
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.ChoiceSetting
import org.pawtrace.core.domain.settings.DecimalSetting
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.FlagsSetting
import org.pawtrace.core.domain.settings.IntSetting
import org.pawtrace.core.domain.settings.SettingsSchema
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.settings.entry.DecimalInput
import org.pawtrace.feature.settings.entry.DemoScenarios
import org.pawtrace.feature.settings.entry.SettingEntry
import org.pawtrace.feature.settings.entry.SettingsSection
import org.pawtrace.feature.settings.entry.ValueInput
import org.pawtrace.feature.settings.entry.WholeInput
import org.pawtrace.feature.settings.entry.titleOf
import org.pawtrace.feature.settings.entry.valueText
import org.pawtrace.feature.settings.protocol.FieldTitles
import java.util.Locale
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every parameter of the SDD can be changed (RF-CFG-01). */
@RunWith(AndroidJUnit4::class)
class EntriesTest {
    @get:Rule
    val compose = createComposeRule()

    private val entries = SettingsSection.entries.flatMap { it.entries }

    @Test
    fun `each setting is in one place`() {
        // The menu has the switch of this one, and the profiles of use have a screen of their own.
        val elsewhere =
            listOf(
                Defaults.UI_ADVANCED_SETTINGS,
                Defaults.UI_SETUP_DONE,
                Defaults.UI_USAGE_PROFILE,
                Defaults.UI_USAGE_PROFILE_BEFORE,
            )
        val shown = entries.map { it.setting.key }
        assertEquals(shown.distinct(), shown)
        assertEquals(SettingsSchema.settings.map { it.key }.toSet() - elsewhere.map { it.key }.toSet(), shown.toSet())
    }

    @Test
    fun `without the advanced ones there are few in each section`() {
        for (section in SettingsSection.entries) {
            assertTrue(section.entries(isAdvanced = false).size < MANY, "${section.name} is long")
            assertEquals(section.entries, section.entries(isAdvanced = true))
        }
    }

    @Test
    fun `every option has a name`() {
        val options =
            entries.map { it.setting }.flatMap {
                when (it) {
                    is ChoiceSetting<*> -> it.options
                    is FlagsSetting<*> -> it.options
                    else -> emptyList()
                }
            }
        // The presets of the radio have the names of Meshtastic in all languages.
        val withoutName = options.filter { titleOf(it) == null }.map { it::class.simpleName }.toSet()
        assertEquals(setOf<String?>("RadioPreset", "AnimalSource"), withoutName)
        assertContains(DemoScenarios, Defaults.DEMO_SCENARIO.default)
    }

    @Test
    fun `every value can be read`() {
        val texts = mutableMapOf<String, String>()
        compose.setContent {
            for (entry in entries) {
                val text = AppSettings.DEFAULT.textOf(entry.setting)
                Units.entries.forEach { texts["${entry.setting.key} $it"] = entry.valueText(text, it) }
            }
        }
        compose.waitForIdle()
        assertEquals(entries.size * Units.entries.size, texts.size)
        assertEquals(emptySet(), texts.filterValues { it.isBlank() }.keys)
        assertEquals("300 m", texts["alert.leash.distanceM METRIC"])
        assertEquals("984 ft", texts["alert.leash.distanceM IMPERIAL"])
    }

    private fun inputOf(
        entry: SettingEntry,
        units: Units,
    ): ValueInput? =
        when (val setting = entry.setting) {
            is IntSetting -> WholeInput(setting, entry.measure, units)
            is DecimalSetting -> DecimalInput(setting, entry.measure, Locale.ENGLISH)
            else -> null
        }

    @Test
    fun `every number can be written again`() {
        for (entry in entries) {
            val default = AppSettings.DEFAULT.textOf(entry.setting)
            for (units in Units.entries) {
                val input = inputOf(entry, units) ?: continue
                val what = "${entry.setting.key} in $units"
                listOf(input.first, input.last, input.write(default)).forEach {
                    assertNotNull(input.read(it), "$it for $what")
                }
                if (units == Units.METRIC) assertEquals(default, input.read(input.write(default)), what)
            }
        }
    }

    @Test
    fun `a number out of its range or with letters cannot be saved`() {
        val leash = entries.first { it.setting == Defaults.ALERT_LEASH_DISTANCE_M }
        val input = WholeInput(Defaults.ALERT_LEASH_DISTANCE_M, leash.measure, Units.METRIC)
        listOf("", "far", "-5", "999999999").forEach { assertNull(input.read(it), it) }
    }

    @Test
    fun `decimals can have a comma`() {
        val setting = Defaults.ALERT_LEASH_CRITICAL_MULTIPLIER
        val measure = entries.first { it.setting == setting }.measure
        val spanish = DecimalInput(setting, measure, Locale.forLanguageTag("es"))
        assertEquals("1,5", spanish.write("1.5"))
        assertEquals(listOf("1.5", "1.5", null), listOf("1,5", " 1.5 ", "1,5,2").map(spanish::read))
    }

    @Test
    fun `every value of the protocol has a name`() {
        assertEquals(DefaultProtocolProfile.value.toFields().keys, FieldTitles.keys)
    }

    private companion object {
        const val MANY = 9
    }
}
