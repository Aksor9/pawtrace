package org.pawtrace.core.domain.sharing

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.testing.contract.Samples
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GroupPackageFormatTest {
    private val format = GroupPackageFormat()
    private val channel = GroupChannel("Animals", Secret(ByteArray(32) { it.toByte() }))
    private val luna =
        SharedAnimal("Luna", Samples.DOG.id, ColorArgb(0xFF00_0A5F), "dog", Samples.NODE, PublicKey("a2V5"))
    private val goat = Species(SpeciesId("goat"), "Goat", "paw", maxSpeedKmh = 25)
    private val content =
        GroupPackage(
            channel,
            NetworkMode.ISOLATED,
            RadioPreset.MEDIUM_SLOW,
            listOf(Samples.DOG, goat),
            listOf(luna, SharedAnimal("Ñusta 🐐", goat.id, ColorArgb(0xFFFF_FFFF), "paw")),
        )

    private fun read(
        text: String,
        password: String? = null,
    ) = format.read(text, password)

    /** Whoever has this file has to be able to read it in ten years, so this text never changes (ADR-014). */
    @Test
    fun `the first version of the document`() {
        val text = javaClass.getResource("/sharing/group-1.json")!!.readText().trim()
        assertEquals(text, format.write(content))
        assertEquals(AppResult.Ok(content), read(text))
    }

    @Test
    fun `the first version of the document, with whose a collar is`() {
        val text = javaClass.getResource("/sharing/group-1-owned.json")!!.readText().trim()
        val owned = content.copy(collars = listOf(Samples.owned(Samples.NODE, Samples.START)))
        assertEquals(text, format.write(owned))
        assertEquals(AppResult.Ok(owned), read(text))
    }

    /** Made by another program, so that both parts of this one can not be wrong in the same way. */
    @Test
    fun `the first version with a password`() {
        val text = javaClass.getResource("/sharing/group-1-password.json")!!.readText()
        assertEquals(AppResult.Ok(content), read(text, "perras de montaña"))
        assertEquals(AppResult.Ok(content), read(text, "perras de montan\u0303a"), "Another keyboard")
    }

    @Test
    fun `with a password nobody else reads it`() {
        val text = format.write(content, "correct horse")
        listOf("Animals", "Luna", channel.hash.toString() + "}").forEach { assertFalse(it in text, it) }
        assertEquals(AppResult.Ok(content), read(text, "correct horse"))
        assertEquals(AppResult.Err(AppError.PasswordNeeded), read(text))
        assertEquals(AppResult.Err(AppError.PasswordNeeded), read(text, ""))
        assertEquals(AppResult.Err(AppError.WrongPassword), read(text, "Correct horse"))
        assertTrue(text != format.write(content, "correct horse"), "The same twice would say that it is the same")
    }

    @Test
    fun `somebody has changed it`() {
        val text = format.write(content, "correct horse")
        val data = text.substringAfter(""""data":"""")
        val changed = text.replace(data, (if (data.first() == 'A') "B" else "A") + data.drop(1))
        assertEquals(AppResult.Err(AppError.WrongPassword), read(changed, "correct horse"))
        val key = format.write(content).replace("AAECAwQF", "AAECAwQG")
        assertEquals(AppResult.Err(AppError.DocumentUnreadable), read(key), "It is not the key of this hash")
    }

    @Test
    fun `a later version can add something, or be another thing`() {
        val text = format.write(content)
        assertEquals(AppResult.Ok(content), read(text.replace(""""animals"""", """"new":[1],"animals"""")))
        assertEquals(AppResult.Err(AppError.DocumentTooNew), read(text.replace(""""version":1""", """"version":2""")))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "hello", "[]", "{}",
            """{"format":"pawtrace-group"}""",
            """{"format":"pawtrace-group","version":1}""",
            """{"format":"other","version":1,"content":{}}""",
            """{"format":"pawtrace-group","version":1,"content":{}}""",
        ],
    )
    fun `other files`(text: String) {
        assertEquals(AppResult.Err(AppError.DocumentUnreadable), read(text))
    }

    @ParameterizedTest
    @ValueSource(strings = [""""iterations":600000>"iterations":2000000000""", "PBKDF2-HMAC-SHA256>scrypt"])
    fun `a file can not keep the phone busy`(change: String) {
        val (old, new) = change.split(">")
        val text = format.write(content, "correct horse").replace(old, new)
        assertEquals(AppResult.Err(AppError.DocumentUnreadable), read(text, "correct horse"))
    }

    /** SDD §16: whatever the file has, the app only says that it can not read it. */
    @Test
    fun `any change in the text is an answer, not a failure`() {
        val random = Random(7)
        val text = format.write(content)
        repeat(20_000) {
            val at = random.nextInt(text.length)
            val end = (at + random.nextInt(4)).coerceAtMost(text.length)
            val noise = String(CharArray(random.nextInt(4)) { random.nextInt(32, 127).toChar() })
            read(text.replaceRange(at, end, noise))
        }
    }
}
