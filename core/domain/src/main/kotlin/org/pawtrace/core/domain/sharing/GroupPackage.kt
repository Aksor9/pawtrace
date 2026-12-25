package org.pawtrace.core.domain.sharing

import org.pawtrace.core.domain.nodes.OwnedCollar
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId

/**
 * What a user gives to another one so that both see the same animals (UJ-06). Whoever has it has the key of
 * the [channel].
 */
public data class GroupPackage(
    public val channel: GroupChannel,
    public val networkMode: NetworkMode,
    public val radioPreset: RadioPreset,
    /** Those of the [animals]. */
    public val species: List<Species> = emptyList(),
    public val animals: List<SharedAnimal> = emptyList(),
    /** Whose the collars of the [animals] are. Nobody knows it if they were not set up with the app. */
    public val collars: List<OwnedCollar> = emptyList(),
) {
    init {
        val known = species.map { it.id }
        require(animals.all { it.speciesId in known }) { "Animal of an unknown species" }
    }
}

/** Only what helps to recognise the animal. Its photo, its notes and its chip stay in the phone. */
public data class SharedAnimal(
    public val name: String,
    public val speciesId: SpeciesId,
    public val color: ColorArgb,
    public val iconKey: String,
    /** The node that it wears. */
    public val node: NodeNum? = null,
    /** That of the [node], so that nobody can pass off another one as this. */
    public val publicKey: PublicKey? = null,
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
        require(iconKey.isNotBlank()) { "Blank icon" }
    }
}
