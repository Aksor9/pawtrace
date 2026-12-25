package org.pawtrace.core.datastore

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import java.io.File
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class FileProtocolProfilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val usual = DefaultProtocolProfile.value
    private val other = usual.copy(tcpPort = 4404)
    private val file get() = File(folder.root, "profile.json")

    private fun open(file: File = this.file) = FileProtocolProfiles(file, SilentLogger, EmptyCoroutineContext)

    @Test
    fun `what the user chooses waits for the next start`() =
        runTest {
            val profiles = open()
            assertEquals(AppResult.Ok(Unit), profiles.choose(other))
            assertEquals(listOf(usual, other), listOf(profiles.inUse, profiles.chosen.first()))
            assertEquals(other, open().inUse)

            assertEquals(AppResult.Ok(Unit), open().reset())
            assertEquals(usual, open().inUse)
        }

    @Test
    fun `the usual values leave no file, so they follow those of the app`() =
        runTest {
            val profiles = open()
            profiles.choose(other)
            profiles.choose(usual)
            assertFalse(file.exists())
        }

    @Test
    fun `a profile that is not valid changes nothing`() =
        runTest {
            val profiles = open()
            assertEquals(AppResult.Err(AppError.InvalidInput("tcpPort")), profiles.choose(usual.copy(tcpPort = 0)))
            assertEquals(usual, profiles.chosen.first())
        }

    @Test
    fun `a damaged file does not stop the app`() {
        file.writeText("{")
        assertEquals(usual, open().inUse)
        assertEquals(usual, open(folder.root).inUse, "Nor something that is not a file")
    }

    @Test
    fun `it says when it cannot write`() =
        runTest {
            val profiles = open(File(folder.root, "missing/profile.json"))
            assertIs<AppError.Storage>(assertIs<AppResult.Err>(profiles.choose(other)).error)
            assertEquals(usual, profiles.chosen.first())
        }
}
