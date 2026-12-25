package org.pawtrace.core.domain.protocol

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult

/** Keeps the constants of the protocol, if the user has changed any (RF-CFG-05). */
public interface ProtocolProfiles {
    /** What this app works with. It does not change until the app starts again. */
    public val inUse: ProtocolProfile

    /** What the app will work with the next time that it starts. */
    public val chosen: Flow<ProtocolProfile>

    /** Fails with `AppError.InvalidInput` if the [profile] is not valid, and changes nothing. */
    public suspend fun choose(profile: ProtocolProfile): AppResult<Unit>

    /** Goes back to the values of Meshtastic, also to those of the next versions of the app. */
    public suspend fun reset(): AppResult<Unit>
}
