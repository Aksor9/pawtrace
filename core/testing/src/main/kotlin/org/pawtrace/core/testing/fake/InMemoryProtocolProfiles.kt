package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.MutableStateFlow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfileValidator
import org.pawtrace.core.domain.protocol.ProtocolProfiles

/** Uses [inUse] until the test makes another one, as the app does until its next start. */
public class InMemoryProtocolProfiles(
    override val inUse: ProtocolProfile = DefaultProtocolProfile.value,
) : ProtocolProfiles {
    override val chosen: MutableStateFlow<ProtocolProfile> = MutableStateFlow(inUse)

    override suspend fun choose(profile: ProtocolProfile): AppResult<Unit> =
        ProtocolProfileValidator.validate(profile).map { chosen.value = it }

    override suspend fun reset(): AppResult<Unit> = choose(DefaultProtocolProfile.value)
}
