package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.testing.fake.InMemorySecretStore
import kotlin.io.encoding.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GroupChannelsTest {
    private val masker = SecretMasker()
    private val secrets = InMemorySecretStore()
    private val channels = GroupChannels(secrets, masker, DefaultProtocolProfile.value)

    /** RF-PRV-04. */
    @Test
    fun `a new channel has a random key of 256 bits`() =
        runTest {
            assertEquals(AppResult.Ok(null), channels.read())
            val first = channels.create(" Animals ").ok()
            assertEquals("Animals", first.name)
            assertEquals(256, first.key.reveal().size * Byte.SIZE_BITS)
            assertEquals(first, channels.read().ok())
            val second = channels.create("Animals").ok()
            assertNotEquals(first.key, second.key)
            assertEquals(second, channels.read().ok())
        }

    @Test
    fun `the key never appears in the logs`() =
        runTest {
            val made = channels.create("Animals").ok()
            val key = Base64.encode(made.key.reveal())
            assertEquals("key ${SecretMasker.MASK}", masker.mask("key $key"))
            assertFalse(key in made.toString())
            // Another process has to know it before it can hide it.
            val later = SecretMasker()
            GroupChannels(secrets, later, DefaultProtocolProfile.value).read().ok()
            assertEquals(SecretMasker.MASK, later.mask(key))
        }

    @Test
    fun `whoever looks at the channel sees each change`() =
        runTest {
            val seen = mutableListOf<AppResult<GroupChannel?>>()
            backgroundScope.launch { channels.channel.collect { seen += it } }
            runCurrent()
            val made = channels.create("Animals").ok()
            runCurrent()
            assertEquals(listOf(null, made), seen.map { it.ok() })
        }

    @Test
    fun `the channel that the nodes already have`() =
        runTest {
            val own =
                NodeChannel("our: dogs", Secret(ByteArray(16) { 7 }), isPublic = false, positionPrecisionBits = 32)
            val adopted = channels.adopt(own).ok()
            assertEquals(adopted, channels.channel.first().ok())
            assertTrue(adopted.isOf(own))
            assertFalse(adopted.isOf(own.copy(name = "others")))
            assertFalse(adopted.isOf(own.copy(key = Secret(ByteArray(16)))))
            val public = own.copy(key = Secret(byteArrayOf(1)), isPublic = true)
            assertEquals(AppResult.Err(AppError.PublicChannel), channels.adopt(public))
            assertEquals(adopted, channels.read().ok())
        }

    /** The firmware keeps 11 bytes, and an accent takes two. */
    @Test
    fun `a name that does not fit is refused`() =
        runTest {
            val names =
                mapOf(
                    "" to false,
                    "   " to false,
                    "elevenbytes" to true,
                    "twelve bytes" to false,
                    "ñññññ" to true,
                    "ññññññ" to false,
                )
            assertEquals(names, names.mapValues { (name) -> channels.isValidName(name) })
            assertEquals(AppResult.Err(AppError.InvalidInput("name")), channels.create("twelve bytes"))
            assertEquals(AppResult.Ok(null), channels.read())
        }

    private fun <T> AppResult<T>.ok(): T = assertIs<AppResult.Ok<T>>(this).value
}
