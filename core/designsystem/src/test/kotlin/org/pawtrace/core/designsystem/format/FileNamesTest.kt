package org.pawtrace.core.designsystem.format

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class FileNamesTest {
    private val noon = Instant.parse("2026-03-14T12:00:00Z")

    @Test
    fun `a name keeps its letters and has no signs`() {
        assertEquals("Peña-Oroel-2026-03-14.gpx", fileName("Peña Oroel", noon, "gpx"))
        assertEquals("Luna-Nala-2026-03-14.csv", fileName("../Luna/Nala: \"!\".", noon, "csv"))
        assertEquals("2026-03-14.csv", fileName("🐕", noon, "csv"))
    }
}
