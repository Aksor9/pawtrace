package org.pawtrace.core.domain.sharing

import org.pawtrace.core.common.AppResult

/** The links and QR codes with which the apps of Meshtastic share a channel. */
public fun interface ChannelLinks {
    /** A group without animals, an error if the app can not use that channel, or `null` if [text] is something else. */
    public fun read(text: String): AppResult<GroupPackage>?
}
