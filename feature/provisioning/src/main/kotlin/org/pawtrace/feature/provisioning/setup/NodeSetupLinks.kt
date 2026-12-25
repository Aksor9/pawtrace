package org.pawtrace.feature.provisioning.setup

import org.pawtrace.core.domain.provisioning.NodeTemplate

/** Where the user can go from the setup of a node. */
class NodeSetupLinks(
    val onBack: () -> Unit,
    /** To connect with another node. */
    val onOpenGateways: () -> Unit,
    val onEditTemplate: (NodeTemplate) -> Unit,
)
