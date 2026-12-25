package org.pawtrace.core.domain.protocol

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class ProfileFieldsTest {
    private val profile = DefaultProtocolProfile.value

    @Test
    fun `all the values are there, except the version of the document`() {
        val fields = profile.toFields()
        assertFalse("schemaVersion" in fields)
        assertEquals("4403", fields["tcpPort"])
        assertEquals("2.5.0", fields["minFirmware"])
        assertEquals("[148,195]", fields["frameStart"])
    }

    @Test
    fun `writing the same value changes nothing`() {
        profile.toFields().forEach { (name, text) ->
            assertEquals(AppResult.Ok(profile), profile.withField(name, text), name)
        }
    }

    @Test
    fun `each value can change alone`() {
        assertEquals(AppResult.Ok(profile.copy(tcpPort = 4404)), profile.withField("tcpPort", " 4404 "))
        assertEquals(AppResult.Ok(profile.copy(minFirmware = "2.6.0")), profile.withField("minFirmware", "2.6.0 "))
        assertEquals(AppResult.Ok(profile.copy(frameStart = listOf(1, 2))), profile.withField("frameStart", "[1, 2]"))
    }

    @ParameterizedTest
    @CsvSource(
        "tcpPort, 0",
        "tcpPort, many",
        "tcpPort, ''",
        "tcpPort, {",
        "bleServiceUuid, 1234",
        "frameStart, '[1, 2, 3]'",
        "regions, '{}'",
        "schemaVersion, 2",
        "unknown, 1",
    )
    fun `what is not valid says where`(
        name: String,
        text: String,
    ) {
        val error = assertIs<AppResult.Err>(profile.withField(name, text)).error
        assertEquals(AppError.InvalidInput(name), error)
    }
}
