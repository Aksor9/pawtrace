package org.pawtrace.core.domain.map

import kotlinx.coroutines.test.runTest
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.testing.fake.InMemorySecretStore
import kotlin.test.Test
import kotlin.test.assertEquals

class MapKeysTest {
    private val secrets = InMemorySecretStore()
    private val keys = MapKeys(secrets)

    @Test
    fun `each source has its own key`() =
        runTest {
            keys.save(source.id, Secret("abc")).ok()
            assertEquals(true, keys.has(source.id).ok())
            assertEquals(false, keys.has(MapSourceId("other")).ok())
            assertEquals(Secret("abc"), secrets.read(MapKeys.nameOf(source.id)).ok())
            keys.delete(source.id).ok()
            assertEquals(false, keys.has(source.id).ok())
        }
}
