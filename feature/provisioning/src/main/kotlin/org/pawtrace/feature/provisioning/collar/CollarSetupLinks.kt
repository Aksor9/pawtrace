package org.pawtrace.feature.provisioning.collar

import org.pawtrace.core.model.NodeNum

/** Where the user can go from the setup of a collar. */
class CollarSetupLinks(
    val onBack: () -> Unit,
    /** To connect the node of the user. */
    val onOpenGateways: () -> Unit,
    /** To create the private channel of the group. */
    val onOpenGroup: () -> Unit,
    /** To write in the node of the user what the collars will have. */
    val onOpenSetup: () -> Unit,
    /** For a new animal that wears the collar. */
    val onNewAnimal: (NodeNum) -> Unit,
    /** To choose which of the animals wears it. */
    val onOpenNode: (NodeNum) -> Unit,
)
