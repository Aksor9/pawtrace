package org.pawtrace.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.domain.repository.SecretStore
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.Base64
import kotlin.coroutines.CoroutineContext

/** Names and encrypted values, in Base64. */
@Serializable
internal data class StoredSecrets(
    val values: Map<String, String> = emptyMap(),
)

/**
 * Secrets encrypted with a key of the Android Keystore, in a file that no backup copies.
 *
 * Every secret that goes through here is registered in the [masker], so that it can not appear in the
 * logs (RNF-SEC-02).
 */
class KeystoreSecretStore internal constructor(
    private val store: DataStore<StoredSecrets>,
    private val cipher: SecretCipher,
    private val masker: SecretMasker,
    private val io: CoroutineContext,
) : SecretStore {
    override suspend fun read(name: SecretName): AppResult<Secret?> =
        guarded("read secret") {
            val encrypted = store.data.first().values[name.value]
            encrypted
                ?.let { Secret(cipher.decrypt(name.value, Base64.getDecoder().decode(it))) }
                ?.also(::mask)
        }

    override suspend fun write(
        name: SecretName,
        secret: Secret,
    ): AppResult<Unit> =
        guarded("save secret") {
            mask(secret)
            val encrypted = Base64.getEncoder().encodeToString(cipher.encrypt(name.value, secret.reveal()))
            store.updateData { it.copy(values = it.values + (name.value to encrypted)) }
        }

    override suspend fun delete(name: SecretName): AppResult<Unit> =
        guarded("delete secret") {
            store.updateData { it.copy(values = it.values - name.value) }
        }

    private fun mask(secret: Secret) {
        val bytes = secret.reveal()
        // The shortest channel keys are public constants of Meshtastic. Masking one byte would only
        // destroy the logs.
        if (bytes.size < MIN_MASKED_BYTES) return
        masker.register(bytes)
        masker.register(secret.revealText())
    }

    /** The causes are not reported: a message of the cipher or of the file could carry data. */
    private suspend fun <T> guarded(
        operation: String,
        block: suspend () -> T,
    ): AppResult<T> =
        try {
            AppResult.Ok(withContext(io) { block() })
        } catch (_: IOException) {
            AppResult.Err(AppError.Storage(operation))
        } catch (_: GeneralSecurityException) {
            AppResult.Err(AppError.Storage(operation))
        }

    companion object {
        private const val TAG = "secrets"
        private const val FILE_NAME = "secrets.json"
        private const val MIN_MASKED_BYTES = 4

        /** Opens the secrets of the app. Call it once per process. */
        fun open(
            context: Context,
            scope: CoroutineScope,
            io: CoroutineContext,
            masker: SecretMasker,
            logger: Logger,
        ): KeystoreSecretStore {
            // Android never copies this directory, whatever the backup rules say.
            val file = File(context.noBackupFilesDir, FILE_NAME)
            return KeystoreSecretStore(store(file, scope, logger), SecretCipher(KeystoreKey::get), masker, io)
        }

        internal fun store(
            file: File,
            scope: CoroutineScope,
            logger: Logger,
        ): DataStore<StoredSecrets> =
            DataStoreFactory.create(
                serializer = JsonSerializer(StoredSecrets.serializer(), StoredSecrets()),
                corruptionHandler =
                    ReplaceFileCorruptionHandler {
                        logger.log(LogLevel.ERROR, TAG, "The secrets were damaged and are lost")
                        StoredSecrets()
                    },
                scope = scope,
                produceFile = { file },
            )
    }
}
