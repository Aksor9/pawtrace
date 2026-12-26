package org.pawtrace.core.domain.settings

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.SubjectOverrides
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsTest {
    private class Expected(
        val key: String,
        val overrideLevel: String,
        val default: String,
        val range: String,
    )

    private val expected =
        checkNotNull(javaClass.getResource("/expected-settings.tsv"))
            .readText()
            .lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('\t') }
            .map { (key, level, default, range) -> Expected(key, level, default, range) }

    @Test
    fun `the schema has the settings of the SDD and no others`() {
        assertEquals(expected.map { it.key }.sorted(), SettingsSchema.settings.map { it.key }.sorted())
        assertNull(SettingsSchema.find("fresh.staleAfterSec"))
    }

    @TestFactory
    fun `each setting has the default and range of the SDD`(): List<DynamicTest> =
        expected.map { row -> dynamicTest(row.key) { assertMatches(row, assertNotNull(SettingsSchema.find(row.key))) } }

    private fun <T : Any> assertMatches(
        row: Expected,
        setting: Setting<T>,
    ) {
        assertEquals(row.overrideLevel, setting.overrideLevel.name)
        assertTrue(setting.accepts(setting.default))
        assertEquals(setting.default, setting.decode(setting.encode(setting.default)))
        when (setting) {
            is IntSetting -> {
                assertEquals(row.default.toInt(), setting.default)
                assertEquals(row.range, "${setting.range.first}..${setting.range.last}")
                assertNull(setting.decode((setting.range.last + 1).toString()))
                assertNull(setting.decode((setting.range.first - 1).toString()))
            }

            is DecimalSetting -> {
                val (min, max) = row.range.split("..").map(String::toDouble)
                assertEquals(row.default.toDouble(), setting.default)
                assertEquals(min..max, setting.range)
                assertNull(setting.decode((max + 0.01).toString()))
            }

            is ToggleSetting -> {
                assertEquals(row.default.toBooleanStrict(), setting.default)
            }

            is ChoiceSetting<*> -> {
                assertEquals(row.default, setting.default.name)
                if (row.range != "*") assertEquals(row.range, setting.options.joinToString(",") { it.name })
            }

            is FlagsSetting<*> -> {
                assertEquals(row.default.split(',').toSet(), setting.default.map { it.name }.toSet())
            }

            is IdSetting -> {
                assertEquals(row.default, setting.default)
                listOf("", "../demo", "Demo").forEach { assertFalse(setting.accepts(it)) }
            }

            is LanguageSetting -> {
                assertEquals(row.default, setting.default)
                listOf("es", "pt-BR", "").forEach { assertTrue(setting.accepts(it)) }
                listOf("ES", "es_ES", "Spanish").forEach { assertFalse(setting.accepts(it)) }
            }

            is MemoSetting -> {
                assertEquals(row.default, setting.default)
            }

            is UrlSetting -> {
                assertFalse(setting.accepts("http://example.org/catalog.json"))
            }
        }
    }

    @Test
    fun `unset values follow the default and changes can be reset`() {
        val changed = assertNotNull(AppSettings.DEFAULT.with(Defaults.ALERT_LEASH_DISTANCE_M, 500).getOrNull())
        assertEquals(500, changed[Defaults.ALERT_LEASH_DISTANCE_M])
        assertTrue(changed.isChanged(Defaults.ALERT_LEASH_DISTANCE_M))
        assertFalse(changed.isChanged(Defaults.FRESH_TICK_SEC))
        assertEquals(AppSettings.DEFAULT, changed.reset(Defaults.ALERT_LEASH_DISTANCE_M))
        assertEquals(300, AppSettings.DEFAULT[Defaults.ALERT_LEASH_DISTANCE_M])
    }

    @Test
    fun `a value out of range is rejected with its key`() {
        val result = AppSettings.DEFAULT.with(Defaults.ALERT_LEASH_DISTANCE_M, 19)
        assertEquals(AppResult.Err(AppError.InvalidInput("alert.leash.distanceM")), result)
    }

    @Test
    fun `stored settings survive a round trip and ignore what they do not know`() {
        val settings =
            AppSettings.DEFAULT
                .with(Defaults.UI_UNITS, Units.IMPERIAL)
                .flatMap { it.with(Defaults.POS_UERE_M, 8) }
                .flatMap {
                    it.with(
                        Defaults.TPL_TRACKER_POSITION_FLAGS,
                        setOf(PositionFlag.DOP, PositionFlag.ALTITUDE),
                    )
                }.flatMap { it.with(Defaults.UI_KEEP_SCREEN_ON, true) }
                .getOrNull()
        val stored = assertNotNull(settings).encode()
        assertEquals("ALTITUDE,DOP", stored["tpl.tracker.positionFlags"])
        assertEquals(settings, AppSettings.decode(stored))
        assertEquals(settings.hashCode(), AppSettings.decode(stored).hashCode())

        val foreign =
            mapOf(
                "from.the.future" to "1",
                "ui.units" to "CUBITS",
                "pos.uereM" to "9000",
                "ui.theme" to "DARK",
            )
        assertEquals(mapOf("ui.theme" to "DARK"), AppSettings.decode(foreign).encode())
        val badFlags = mapOf("tpl.tracker.positionFlags" to "ALTITUDE,NOPE")
        assertEquals(AppSettings.DEFAULT, AppSettings.decode(badFlags))
        val noFlags = AppSettings.decode(mapOf("tpl.tracker.positionFlags" to ""))
        assertEquals(emptySet(), noFlags[Defaults.TPL_TRACKER_POSITION_FLAGS])
    }

    @Test
    fun `a subject inherits what it does not change and says where each value comes from`() {
        val global = assertNotNull(AppSettings.DEFAULT.with(Defaults.ALERT_LOW_BATTERY_PCT, 30).getOrNull())
        val greyhound = Species(SpeciesId("greyhound"), "Greyhound", "paw", maxSpeedKmh = 70)
        val own = SubjectOverrides(leashDistanceM = 1_000, staleAfterIntervals = 1, outingModeEnabled = true)
        val effective = EffectiveSubjectSettings(own, greyhound, global)

        assertEquals(EffectiveValue(1_000, ValueOrigin.ANIMAL), effective.leashDistanceM)
        assertEquals(EffectiveValue(true, ValueOrigin.ANIMAL), effective.outingModeEnabled)
        assertEquals(EffectiveValue(30, ValueOrigin.GLOBAL), effective.lowBatteryPct)
        assertEquals(EffectiveValue(60, ValueOrigin.GLOBAL), effective.expectedIntervalSec)
        assertEquals(EffectiveValue(15, ValueOrigin.GLOBAL), effective.lostAfterIntervals)
        assertEquals(EffectiveValue(70, ValueOrigin.SPECIES), effective.maxSpeedKmh)
        // One interval would raise false alarms: the setting does not accept it (REV-03).
        assertEquals(EffectiveValue(5, ValueOrigin.GLOBAL), effective.staleAfterIntervals)
        val plain = EffectiveSubjectSettings(SubjectOverrides(), species = null, global)
        assertEquals(EffectiveValue(50, ValueOrigin.GLOBAL), plain.maxSpeedKmh)
    }
}
