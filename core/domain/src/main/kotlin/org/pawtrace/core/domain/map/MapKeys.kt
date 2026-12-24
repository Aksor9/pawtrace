package org.pawtrace.core.domain.map

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.model.MapSourceId

/** The keys that some providers of maps give to the user (SDD §12.3). */
public class MapKeys(
    private val secrets: SecretStore,
) {
    public suspend fun has(id: MapSourceId): AppResult<Boolean> = secrets.read(nameOf(id)).map { it != null }

    public suspend fun save(
        id: MapSourceId,
        key: Secret,
    ): AppResult<Unit> = secrets.write(nameOf(id), key)

    public suspend fun delete(id: MapSourceId): AppResult<Unit> = secrets.delete(nameOf(id))

    public companion object {
        /** Where the key of the user for a source is kept. */
        public fun nameOf(id: MapSourceId): SecretName = SecretName("map-source-key.${id.value}")
    }
}
