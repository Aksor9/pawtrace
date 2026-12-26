package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.domain.repository.SecretStore
import java.util.concurrent.ConcurrentHashMap

/** For tests only: it encrypts nothing. */
public class InMemorySecretStore : SecretStore {
    private val secrets = ConcurrentHashMap<String, Secret>()

    /** What the next writes answer. */
    public var failure: AppResult.Err? = null

    override suspend fun read(name: SecretName): AppResult<Secret?> = AppResult.Ok(secrets[name.value])

    override suspend fun write(
        name: SecretName,
        secret: Secret,
    ): AppResult<Unit> {
        failure?.let { return it }
        secrets[name.value] = secret
        return DONE
    }

    override suspend fun delete(name: SecretName): AppResult<Unit> {
        secrets.remove(name.value)
        return DONE
    }
}
