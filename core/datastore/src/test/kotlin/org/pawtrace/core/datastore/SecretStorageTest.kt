package org.pawtrace.core.datastore

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.testing.contract.SecretStoreContract
import java.io.File
import java.util.Base64
import javax.crypto.KeyGenerator
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

/** Robolectric has no Android Keystore: these tests use an AES key in memory instead. */
@RunWith(AndroidJUnit4::class)
class SecretStorageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val masker = SecretMasker()
    private val logged = mutableListOf<String>()
    private val logger = MaskingLogger(masker) { logged += it.message }
    private val name = SecretName("channel/pack")

    private fun newKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private fun TestScope.store(
        file: File,
        cipher: SecretCipher = newKey().let { key -> SecretCipher { key } },
    ) = KeystoreSecretStore(
        KeystoreSecretStore.store(file, backgroundScope, logger),
        cipher,
        masker,
        backgroundScope.coroutineContext,
    )

    @Test
    fun `meets the contract`() {
        SecretStoreContract.cases { store(File(folder.newFolder(), "secrets.json")) }.forEach { it.run() }
    }

    @Test
    fun `the file does not contain the secret in any form`() =
        runTest {
            val file = File(folder.root, "secrets.json")
            store(file).write(name, Secret("correct horse"))
            val text = file.readText()
            assertFalse("correct horse" in text)
            assertFalse(Base64.getEncoder().encodeToString("correct horse".encodeToByteArray()) in text)
        }

    @Test
    fun `the same secret is never encrypted the same way twice`() {
        val key = newKey()
        val cipher = SecretCipher { key }
        val secret = "correct horse".encodeToByteArray()
        assertNotEquals(cipher.encrypt("a", secret).toList(), cipher.encrypt("a", secret).toList())
    }

    @Test
    fun `a secret moved to another name or with another key can not be read`() =
        runTest {
            val file = File(folder.root, "secrets.json")
            val store = store(file)
            store.write(name, Secret("correct horse"))
            val tampered = File(folder.root, "tampered.json")
            tampered.writeText(file.readText().replace("channel/pack", "channel/other"))
            val failure = AppResult.Err(AppError.Storage("read secret"))
            assertEquals(failure, store(tampered).read(SecretName("channel/other")))

            val copy = file.copyTo(File(folder.root, "copy.json"))
            assertEquals(failure, store(copy).read(name))
        }

    @Test
    fun `a corrupt file loses the secrets, says so and can be used again`() =
        runTest {
            val file = File(folder.root, "secrets.json")
            file.writeText("{")
            val store = store(file)
            assertEquals(AppResult.Ok(null), store.read(name))
            assertEquals(listOf("The secrets were damaged and are lost"), logged)
            assertEquals(AppResult.Ok(Unit), store.write(name, Secret("correct horse")))
        }

    @Test
    fun `secrets are masked in the logs from the moment they are used`() =
        runTest {
            store(File(folder.root, "secrets.json")).write(name, Secret("correct horse"))
            assertFalse("correct horse" in masker.mask("The key is correct horse"))
            assertFalse("636f7272" in masker.mask("The key is 636f727265637420686f727365"))
        }

    @Test
    fun `the public one byte key of Meshtastic does not destroy the logs`() =
        runTest {
            store(File(folder.root, "secrets.json")).write(name, Secret(byteArrayOf(1)))
            assertEquals("2026-01-01", masker.mask("2026-01-01"))
        }

    /** Without a Keystore the store fails, and it does so as a value. */
    @Test
    fun `a phone without Keystore gives an error`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val store =
                KeystoreSecretStore.open(
                    context,
                    backgroundScope,
                    backgroundScope.coroutineContext,
                    masker,
                    logger,
                )
            assertIs<AppResult.Err>(store.write(name, Secret("correct horse")))
        }
}
