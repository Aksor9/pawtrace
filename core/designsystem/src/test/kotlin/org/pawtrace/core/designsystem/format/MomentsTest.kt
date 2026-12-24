package org.pawtrace.core.designsystem.format

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.toKotlinInstant

@RunWith(AndroidJUnit4::class)
class MomentsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val saturday =
        LocalDateTime
            .of(2026, 3, 14, 9, 5)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toKotlinInstant()

    @Test
    fun `a moment has its day only if it is not today`() {
        assertFalse(context.momentText(saturday, now = saturday).contains("March"))
        assertContains(context.momentText(saturday, now = saturday + 1.days), "March 14")
    }

    @Test
    fun `a day has its name`() = assertTrue(context.dayText(saturday).startsWith("Saturday, March 14"))

    @Test
    @Config(qualifiers = "es")
    fun `it starts with a capital in every language`() =
        assertTrue(context.dayText(saturday).startsWith("Sábado, 14 de marzo"))
}
