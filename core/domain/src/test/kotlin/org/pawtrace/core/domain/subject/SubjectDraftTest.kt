package org.pawtrace.core.domain.subject

import kotlinx.serialization.json.Json
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.domain.settings.EffectiveValue
import org.pawtrace.core.domain.settings.OverrideLevel
import org.pawtrace.core.domain.settings.ValueOrigin
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SubjectDraftTest {
    private val nala =
        Samples.subject("Nala").copy(
            photoUri = "file:///photos/1.jpg",
            notes = "Shy",
            identification = "941000012345678",
            overrides = SubjectOverrides(leashDistanceM = 500, lowBatteryPct = 30, outingModeEnabled = true),
            archived = true,
        )
    private val empty = SubjectDraft(color = 0xFFC8_553D, iconKey = "initial")

    @Test
    fun `a new animal needs a name and a species`() {
        assertEquals(setOf(DraftProblem.NO_NAME, DraftProblem.NO_SPECIES), empty.problems)
        assertNull(empty.toSubject(SubjectId("1")))
        assertNull(empty.copy(name = "  ", speciesId = "dog").toSubject(SubjectId("1")))
        assertNull(empty.copy(name = "Nala").toSubject(SubjectId("1")))
        assertEquals(emptySet(), empty.copy(name = "Nala", speciesId = "dog").problems)
    }

    @Test
    fun `its own settings have the same limits as the global ones`() {
        val complete = empty.copy(name = "Nala", speciesId = "dog")
        for (own in SubjectSetting.entries) {
            for (value in listOf(own.setting.range.first, own.setting.range.last)) {
                val animal = assertNotNull(complete.copy(ownSettings = mapOf(own to value)).toSubject(SubjectId("1")))
                assertEquals(value, animal.overrides[own])
            }
            for (value in listOf(own.setting.range.first - 1, own.setting.range.last + 1)) {
                val wrong = complete.copy(ownSettings = mapOf(own to value))
                assertEquals(setOf(DraftProblem.WRONG_SETTING), wrong.problems)
                assertNull(wrong.toSubject(SubjectId("1")))
            }
        }
    }

    @Test
    fun `nothing changes if the user changes nothing`() {
        assertEquals(nala, SubjectDraft.of(nala).toSubject(nala.id, nala))
    }

    @Test
    fun `an animal can go back to the global settings`() {
        val global = SubjectDraft.of(nala).copy(ownSettings = emptyMap(), outingMode = null)
        val changed = global.copy(name = " Kira ", notes = "\n")
        val expected = nala.copy(name = "Kira", notes = "", overrides = SubjectOverrides())
        assertEquals(expected, changed.toSubject(nala.id, nala))
    }

    @Test
    fun `it can be kept as text`() {
        val draft = SubjectDraft.of(nala)
        assertEquals(draft, Json.decodeFromString<SubjectDraft>(Json.encodeToString(draft)))
    }

    /** RF-ANI-03: an empty value uses the global one, and the form says which one it is. */
    @Test
    fun `an animal inherits each setting that it does not have`() {
        for (own in SubjectSetting.entries) {
            assertEquals(OverrideLevel.ANIMAL, own.setting.overrideLevel)
            val mine = own.setting.range.last
            val alone = EffectiveSubjectSettings(SubjectOverrides().with(own, mine), null, AppSettings.DEFAULT)
            for (other in SubjectSetting.entries) {
                val inherited = EffectiveValue(other.setting.default, ValueOrigin.GLOBAL)
                assertEquals(if (other == own) EffectiveValue(mine, ValueOrigin.ANIMAL) else inherited, alone[other])
            }
            assertEquals(SubjectOverrides(), SubjectOverrides().with(own, mine).with(own, null))
        }
    }

    @Test
    fun `an inherited setting follows the global one`() {
        val global = AppSettings.decode(mapOf(Defaults.ALERT_LEASH_DISTANCE_M.key to "800"))
        val inherited = EffectiveSubjectSettings(SubjectOverrides(), null, global)
        assertEquals(EffectiveValue(800, ValueOrigin.GLOBAL), inherited[SubjectSetting.LEASH_DISTANCE])
        val own = EffectiveSubjectSettings(nala.overrides, null, global)
        assertEquals(EffectiveValue(500, ValueOrigin.ANIMAL), own[SubjectSetting.LEASH_DISTANCE])
    }
}
