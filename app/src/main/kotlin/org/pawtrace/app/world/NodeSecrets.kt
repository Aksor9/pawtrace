package org.pawtrace.app.world

import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.mesh.NodePins
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.repository.SecretStore
import javax.inject.Inject
import javax.inject.Singleton

/** What only the owner of the nodes should know. That of the user is encrypted in the phone. */
@Singleton
class NodeSecrets
    @Inject
    constructor(
        secrets: SecretStore,
        masker: SecretMasker,
        protocol: ProtocolProfile,
    ) {
        /** The private channel. */
        val groups = GroupChannels(secrets, masker, protocol)
        val pins = NodePins(secrets, masker, protocol)
    }
