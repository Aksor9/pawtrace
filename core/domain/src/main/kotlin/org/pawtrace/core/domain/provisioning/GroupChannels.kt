package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.domain.repository.SecretStore
import java.security.SecureRandom
import kotlin.io.encoding.Base64

/** Keeps the private channel of the group (RF-PRV-04). Having it here changes nothing in the nodes. */
public class GroupChannels(
    private val secrets: SecretStore,
    private val masker: SecretMasker,
    private val profile: ProtocolProfile,
) {
    private val random = SecureRandom()
    private val version = MutableStateFlow(0)

    /** Now and each time that it changes. `null` while the group has none. */
    public val channel: Flow<AppResult<GroupChannel?>> = version.map { read() }

    public suspend fun read(): AppResult<GroupChannel?> =
        secrets.read(NAME).map { secret -> secret?.let(::channelOf)?.also(::mask) }

    /** With a new key. If there was another channel, its key is lost, and the nodes that have it are not heard. */
    public suspend fun create(name: String): AppResult<GroupChannel> {
        val key = ByteArray(profile.channelKeyBytes).also(random::nextBytes)
        return save(name.trim(), Secret(key))
    }

    /** Uses the channel that a node already has, for those who come from another app. */
    public suspend fun adopt(channel: NodeChannel): AppResult<GroupChannel> =
        if (channel.isPublic) AppResult.Err(AppError.PublicChannel) else join(GroupChannel(channel.name, channel.key))

    /** Uses that of somebody else, to see the same animals. */
    public suspend fun join(channel: GroupChannel): AppResult<GroupChannel> = save(channel.name, channel.key)

    /** The nodes have little room for a name, and it is measured in bytes. */
    public fun isValidName(name: String): Boolean =
        name.isNotBlank() && name.trim().encodeToByteArray().size <= profile.channelNameMaxBytes

    private suspend fun save(
        name: String,
        key: Secret,
    ): AppResult<GroupChannel> {
        if (!isValidName(name)) return AppResult.Err(AppError.InvalidInput("name"))
        val channel = GroupChannel(name, key).also(::mask)
        return secrets.write(NAME, Secret(channel.asText())).map {
            version.update { it + 1 }
            channel
        }
    }

    /** The storage only knows them together. Alone, the key could also end up in a log (RNF-SEC-02). */
    private fun mask(channel: GroupChannel) = masker.register(channel.key.reveal())

    /** Both in the same secret, so that nothing can separate them. No key has the separator in Base64. */
    private fun GroupChannel.asText() = Base64.encode(key.reveal()) + SEPARATOR + name

    private fun channelOf(secret: Secret): GroupChannel {
        val text = secret.revealText()
        return GroupChannel(text.substringAfter(SEPARATOR), Secret(Base64.decode(text.substringBefore(SEPARATOR))))
    }

    private companion object {
        val NAME = SecretName("group-channel")
        const val SEPARATOR = ':'
    }
}
