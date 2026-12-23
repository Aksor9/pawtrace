package org.pawtrace.core.domain.protocol

import org.pawtrace.core.common.AppResult

/** The values that Meshtastic publishes. They live in a JSON resource, in the format that users edit. */
public object DefaultProtocolProfile {
    private const val RESOURCE = "/protocol/default-profile.json"

    public val value: ProtocolProfile by lazy {
        val text = checkNotNull(javaClass.getResourceAsStream(RESOURCE)) { "Missing $RESOURCE" }
        when (val profile = ProtocolProfile.fromJson(text.use { it.readBytes().decodeToString() })) {
            is AppResult.Ok -> profile.value
            is AppResult.Err -> error("Invalid $RESOURCE: ${profile.error}")
        }
    }
}
