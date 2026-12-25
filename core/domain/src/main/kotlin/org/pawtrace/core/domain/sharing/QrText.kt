package org.pawtrace.core.domain.sharing

import org.pawtrace.core.common.codec.Base45
import org.pawtrace.core.common.codec.deflated
import org.pawtrace.core.common.codec.inflated
import org.pawtrace.core.common.megabytes

/** The text of a QR code with a document of the app inside. */
public object QrText {
    /** Other apps read the code too, and show this. The number is that of the way to pack it. */
    private const val PREFIX = "PAWTRACE1:"

    /** Nothing that fits in a QR code is bigger, unless somebody wants to fill the memory of the phone. */
    private val maxBytes = 1.megabytes.toInt()

    public fun of(document: String): String = PREFIX + Base45.encode(document.encodeToByteArray().deflated())

    /** The document, or `null` if the code has something else. */
    public fun read(text: String): String? =
        text
            .takeIf { it.startsWith(PREFIX) }
            ?.let { Base45.decode(it.removePrefix(PREFIX)) }
            ?.inflated(maxBytes)
            ?.decodeToString()
}
