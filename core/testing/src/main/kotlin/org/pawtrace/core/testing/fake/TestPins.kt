package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.mesh.NodePins
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.SecretStore

/** The PINs of a phone that starts. */
public fun nodePins(
    secrets: SecretStore = InMemorySecretStore(),
    masker: SecretMasker = SecretMasker(),
): NodePins = NodePins(secrets, masker, DefaultProtocolProfile.value)
