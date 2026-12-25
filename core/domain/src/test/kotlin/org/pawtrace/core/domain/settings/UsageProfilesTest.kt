package org.pawtrace.core.domain.settings

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertAll
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.getOrNull
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class UsageProfilesTest {
    /** Some that the profiles decide, one that they do not, and one with the value of a profile. */
    private val own =
        assertNotNull(
            AppSettings.DEFAULT
                .with(Defaults.ALERT_LEASH_DISTANCE_M, 77)
                .flatMap { it.with(Defaults.POS_TRACK_DURATION_MIN, 720) }
                .flatMap { it.with(Defaults.UI_UNITS, Units.IMPERIAL) }
                .getOrNull(),
        )

    private fun AppSettings.changing(meters: Int) =
        assertNotNull(with(Defaults.ALERT_LEASH_DISTANCE_M, meters).getOrNull())

    @Test
    fun `undoing a profile leaves the settings exactly as they were`() =
        assertAll(
            listOf(AppSettings.DEFAULT, own).flatMap { before ->
                UsageProfiles.profiles.map { profile ->
                    {
                        val chosen = UsageProfiles.choose(profile, before)
                        assertEquals(profile, chosen[Defaults.UI_USAGE_PROFILE])
                        assertTrue(UsageProfiles.canUndo(chosen))
                        // Also after the app has written and read them.
                        assertEquals(before, UsageProfiles.undo(AppSettings.decode(chosen.encode())))
                    }
                }
            },
        )

    @Test
    fun `a profile decides its settings and leaves the others alone`() {
        val livestock = UsageProfiles.choose(UsageProfile.LIVESTOCK, own)
        assertEquals(2_000, livestock[Defaults.ALERT_LEASH_DISTANCE_M])
        assertEquals(Units.IMPERIAL, livestock[Defaults.UI_UNITS])

        val rescue = UsageProfiles.choose(UsageProfile.RESCUE, livestock)
        val alone = UsageProfiles.choose(UsageProfile.RESCUE, AppSettings.DEFAULT)
        UsageProfiles.settings.forEach { assertEquals(alone[it], rescue[it], "$it stays from the previous profile") }
        assertEquals(UsageProfile.LIVESTOCK, UsageProfiles.undo(rescue)[Defaults.UI_USAGE_PROFILE])
    }

    @Test
    fun `hiking with dogs is what the app does without a profile`() {
        val hiking = UsageProfiles.choose(UsageProfile.HIKING, own)
        assertTrue(UsageProfiles.settings.isNotEmpty())
        assertEquals(emptyList(), UsageProfiles.settings.filter(hiking::isChanged))
    }

    @Test
    fun `who changes something of the profile has their own settings`() {
        val chosen = UsageProfiles.choose(UsageProfile.HUNTING, own)
        val changed = chosen.changing(900)
        assertEquals(UsageProfile.CUSTOM, changed[Defaults.UI_USAGE_PROFILE])
        assertFalse(UsageProfiles.canUndo(changed))
        assertEquals(changed, UsageProfiles.undo(changed))
        assertEquals(40, changed[Defaults.ALERT_SPEED_THRESHOLD_KMH], "The rest does not change")

        val reset = chosen.reset(Defaults.CMD_OUTING_MODE_ENABLED)
        assertEquals(UsageProfile.CUSTOM, reset[Defaults.UI_USAGE_PROFILE])
    }

    @Test
    fun `the profile stays if nothing of it changes`() {
        val chosen = UsageProfiles.choose(UsageProfile.HUNTING, own)
        val same = chosen.changing(chosen[Defaults.ALERT_LEASH_DISTANCE_M])
        assertEquals(chosen, same)
        assertEquals(chosen, UsageProfiles.choose(UsageProfile.HUNTING, chosen))
        val other = assertNotNull(chosen.with(Defaults.UI_THEME, ThemeMode.NIGHT).getOrNull())
        assertEquals(UsageProfile.HUNTING, other[Defaults.UI_USAGE_PROFILE])
        assertTrue(UsageProfiles.canUndo(other))
    }

    @Test
    fun `the collars of each profile can do what it asks for`() =
        UsageProfiles.profiles.forEach { profile ->
            val chosen = UsageProfiles.choose(profile, AppSettings.DEFAULT)
            val pace = chosen[Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS]
            assertTrue(chosen[Defaults.TPL_TRACKER_GPS_UPDATE_INTERVAL_SECS] <= pace, "$profile: old positions")
            assertEquals(pace, chosen[Defaults.FRESH_EXPECTED_INTERVAL_SEC], "$profile: another pace")
            val outing = chosen[Defaults.CMD_OUTING_MODE_INTERVAL_SEC]
            assertTrue(chosen[Defaults.CMD_OUTING_MODE_GPS_UPDATE_INTERVAL_SEC] <= outing)
            assertTrue(outing in chosen[Defaults.CMD_SEARCH_MODE_INTERVAL_SEC]..pace)
        }
}
