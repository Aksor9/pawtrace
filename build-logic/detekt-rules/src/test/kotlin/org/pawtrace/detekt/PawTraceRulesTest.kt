package org.pawtrace.detekt

import dev.detekt.api.Config
import dev.detekt.api.Rule
import dev.detekt.test.lint
import dev.detekt.test.utils.compileContentForTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class PawTraceRulesTest {
    private fun Rule.count(
        code: String,
        file: String = "Sample.kt",
    ): Int = lint(compileContentForTest(code, file)).size

    @Test
    fun `NoHardcodedText flags literals that the user would see`() {
        val code =
            """
            fun screen() {
                Text("Hello")
                Text(text = "Hello")
                Icon(icon, contentDescription = "Close")
            }
            """.trimIndent()
        assertEquals(3, NoHardcodedText(Config.empty).count(code))
    }

    @Test
    fun `NoHardcodedText accepts resources, values and symbols`() {
        val code =
            """
            fun screen(name: String) {
                Text(stringResource(R.string.hello))
                Text("${'$'}name")
                Text("·")
                log("Hello")
            }
            """.trimIndent()
        assertEquals(0, NoHardcodedText(Config.empty).count(code))
    }

    @Test
    fun `NoHardcodedUuid flags a UUID literal`() {
        assertEquals(1, NoHardcodedUuid(Config.empty).count("val id = \"$UUID\""))
    }

    @Test
    fun `NoHardcodedUuid accepts other strings and the default profile`() {
        assertEquals(0, NoHardcodedUuid(Config.empty).count("val id = \"6ba1b218\""))
        assertEquals(0, NoHardcodedUuid(Config.empty).count("val id = \"$UUID\"", "DefaultProtocolProfile.kt"))
    }

    @Test
    fun `NoSystemTime flags every way of reading the system clock`() {
        val code =
            """
            val a = System.currentTimeMillis()
            val b = java.time.Instant.now()
            val c = Clock.System.now()
            """.trimIndent()
        assertEquals(3, NoSystemTime(Config.empty).count(code))
    }

    @Test
    fun `NoSystemTime accepts the injected clock and its adapter`() {
        assertEquals(0, NoSystemTime(Config.empty).count("fun f(clock: Clock) = clock.now()"))
        assertEquals(0, NoSystemTime(Config.empty).count("val t = System.currentTimeMillis()", "SystemClock.kt"))
    }

    @Test
    fun `NoMagicSettings flags numbers in the domain`() {
        val code =
            """
            package org.pawtrace.core.domain.alerts
            val a = 60
            val b = 2.5
            val c = 0x10
            val d = 1_000L
            """.trimIndent()
        assertEquals(4, NoMagicSettings(Config.empty).count(code))
    }

    @Test
    fun `NoMagicSettings accepts 0, 1, -1, Defaults and other modules`() {
        val domain =
            """
            package org.pawtrace.core.domain
            val a = 0
            val b = 1L
            val c = -1
            val d = 1.0
            val e = true
            object Defaults { const val STALE_AFTER_INTERVALS = 5 }
            """.trimIndent()
        assertEquals(0, NoMagicSettings(Config.empty).count(domain))
        assertEquals(0, NoMagicSettings(Config.empty).count("package org.pawtrace.core.geo\nval r = 6371.0"))
    }

    private companion object {
        const val UUID = "6ba1b218-15a8-461f-9fa8-5dcae273eafd"
    }
}
