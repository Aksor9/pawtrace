package org.pawtrace.core.domain.sharing

import kotlinx.serialization.Serializable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import kotlin.io.encoding.Base64

/** The document of a [GroupPackage] (RF-EXP-02). Opening or closing one with a password takes a while. */
public class GroupPackageFormat {
    private val format = DocumentFormat("pawtrace-group", VERSION, PackageJson.serializer())

    /** @param password `null` if anyone can read it. */
    public fun write(
        content: GroupPackage,
        password: String? = null,
    ): String = format.write(PackageJson.of(content), password)

    /**
     * Fails with [AppError.PasswordNeeded] or [AppError.WrongPassword] if the user has to write another
     * [password], and with [AppError.DocumentTooNew] or [AppError.DocumentUnreadable] if it does not help.
     */
    public fun read(
        text: String,
        password: String? = null,
    ): AppResult<GroupPackage> =
        format.read(text, password).flatMap { json ->
            try {
                AppResult.Ok(json.toModel())
            } catch (_: IllegalArgumentException) {
                AppResult.Err(AppError.DocumentUnreadable)
            }
        }

    private companion object {
        const val VERSION = 1
    }
}

@Serializable
private class PackageJson(
    val channel: ChannelJson,
    val network: NetworkJson,
    val species: List<SpeciesJson> = emptyList(),
    val animals: List<AnimalJson> = emptyList(),
) {
    fun toModel(): GroupPackage =
        GroupPackage(
            channel.toModel(),
            network.mode,
            network.preset,
            species.map { Species(SpeciesId(it.id), it.name, it.icon, it.maxSpeedKmh) },
            animals.map { it.toModel() },
        )

    companion object {
        fun of(content: GroupPackage) =
            PackageJson(
                with(content.channel) { ChannelJson(name, Base64.encode(key.reveal()), hash) },
                NetworkJson(content.networkMode, content.radioPreset),
                content.species.map { SpeciesJson(it.id.value, it.name, it.iconKey, it.maxSpeedKmh) },
                content.animals.map(AnimalJson::of),
            )
    }
}

@Serializable
private class ChannelJson(
    val name: String,
    /** In Base64. */
    val key: String,
    /** That of Meshtastic, which goes with each packet. */
    val hash: Int,
) {
    fun toModel(): GroupChannel =
        GroupChannel(name, Secret(Base64.decode(key))).also { require(it.hash == hash) { "Damaged channel" } }
}

@Serializable
private class NetworkJson(
    val mode: NetworkMode,
    val preset: RadioPreset,
)

@Serializable
private class SpeciesJson(
    val id: String,
    val name: String,
    val icon: String,
    val maxSpeedKmh: Int? = null,
)

@Serializable
private class AnimalJson(
    val name: String,
    val species: String,
    /** As `#RRGGBB`. */
    val color: String,
    val icon: String,
    /** As `!a1b2c3d4`. */
    val node: String? = null,
    /** The public key of the node, in Base64. */
    val nodeKey: String? = null,
) {
    fun toModel(): SharedAnimal =
        SharedAnimal(
            name,
            SpeciesId(species),
            requireNotNull(ColorArgb.ofHex(color)) { "Wrong colour" },
            icon,
            node?.let { requireNotNull(NodeNum.ofUserId(it)) { "Wrong node" } },
            nodeKey?.let(::PublicKey),
        )

    companion object {
        fun of(animal: SharedAnimal) =
            with(animal) { AnimalJson(name, speciesId.value, color.hex, iconKey, node?.userId, publicKey?.base64) }
    }
}
