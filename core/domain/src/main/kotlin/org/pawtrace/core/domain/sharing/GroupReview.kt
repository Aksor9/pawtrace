package org.pawtrace.core.domain.sharing

import org.pawtrace.core.domain.nodes.OwnedCollar
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.Subject

/** What would change in this phone with the group of somebody else (RF-EXP-04). */
public data class GroupReview(
    public val content: GroupPackage,
    /** The name of the channel that the new one replaces. `null` if there is none, or if it is the same. */
    public val replacedChannel: String? = null,
    /** The phone already has this channel. */
    public val hasChannel: Boolean = false,
    /** The nodes of the user need another radio too. */
    public val isNetworkChanged: Boolean = false,
    public val animals: List<AnimalReview> = emptyList(),
    /** Those that this phone does not have. */
    internal val newSpecies: List<Species> = emptyList(),
) {
    public val isEmpty: Boolean get() = hasChannel && !isNetworkChanged && animals.all { it.isEmpty }
}

/** An animal of somebody else, and the one of this phone that it would change. */
public data class AnimalReview(
    public val shared: SharedAnimal,
    /** `null` if it is new here. */
    public val current: Subject? = null,
    public val changes: Set<AnimalChange> = emptySet(),
    /** Whose its collar is. `null` if nobody knows it. */
    public val collar: OwnedCollar? = null,
    /** Another animal of this phone, which would be left without its collar. */
    public val leftWithoutCollar: Subject? = null,
) {
    public val isEmpty: Boolean get() = current != null && changes.isEmpty()

    /** An animal keeps its collar if nobody says which one it wears. */
    internal val newNode: NodeNum? get() = shared.node.takeIf { current == null || AnimalChange.COLLAR in changes }
}

public enum class AnimalChange {
    NAME,
    SPECIES,

    /** Its colour or its icon. */
    LOOK,
    COLLAR,

    /** Whose the collar is, or how it works by itself. */
    OWNER,
}
