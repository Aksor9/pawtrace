package org.pawtrace.core.mesh

import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.junit.Test
import org.meshtastic.proto.ChannelSet
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config.LoRaConfig
import org.meshtastic.proto.Config.LoRaConfig.ModemPreset
import org.meshtastic.proto.Config.LoRaConfig.RegionCode
import org.meshtastic.sdk.toUrl
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.domain.sharing.GroupPackage
import org.pawtrace.core.model.RadioPreset
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MeshtasticChannelLinksTest {
    private val links = MeshtasticChannelLinks()
    private val key = ByteArray(32) { (it + 1).toByte() }
    private val pack = channel("Pack", key.toByteString())
    private val public = channel("", ByteString.of(1))

    private fun channel(
        title: String,
        secret: ByteString,
        change: ChannelSettings.Builder.() -> Unit = {},
    ) = ChannelSettings
        .Builder()
        .apply {
            name = title
            psk = secret
            change()
        }.build()

    private fun radio(change: LoRaConfig.Builder.() -> Unit = {}) =
        LoRaConfig
            .Builder()
            .apply {
                region = RegionCode.US
                use_preset = true
                modem_preset = ModemPreset.LONG_FAST
                change()
            }.build()

    private fun link(
        vararg channels: ChannelSettings,
        radio: LoRaConfig? = radio(),
    ) = ChannelSet
        .Builder()
        .apply {
            settings = channels.toList()
            lora_config = radio
        }.build()
        .toUrl()

    private fun group(
        mode: NetworkMode,
        preset: RadioPreset = RadioPreset.LONG_FAST,
        name: String = "Pack",
    ) = AppResult.Ok(GroupPackage(GroupChannel(name, Secret(key)), mode, preset))

    /** In the first one, the name of the channel decides the frequency. In the second one, that of the public one. */
    @Test
    fun `the private channel and the radio of a link`() {
        assertEquals(group(NetworkMode.ISOLATED), links.read(link(pack)))
        assertEquals(group(NetworkMode.SHARED), links.read(link(public, pack)))
        val europe =
            radio {
                region = RegionCode.EU_868
                modem_preset = ModemPreset.MEDIUM_FAST
            }
        assertEquals(group(NetworkMode.SHARED, RadioPreset.MEDIUM_FAST), links.read(link(pack, radio = europe)))
        val unnamed = channel("", key.toByteString())
        assertEquals(group(NetworkMode.SHARED, name = "LongFast"), links.read(link(unnamed)))
        val added = link(public, pack).replace("/e/#", "/e/?add=true#")
        assertEquals(group(NetworkMode.SHARED), links.read(added.replace("meshtastic.org", "www.meshtastic.org")))
    }

    @Test
    fun `a channel that anyone can read protects nothing`() {
        assertEquals(AppResult.Err(AppError.PublicChannel), links.read(link(public)))
        assertEquals(AppResult.Err(AppError.PublicChannel), links.read(link(public, channel("Open", ByteString.EMPTY))))
    }

    @Test
    fun `a radio that the app does not know how to copy`() {
        val radios =
            listOf(
                null,
                radio { use_preset = false },
                radio { region = RegionCode.UNSET },
                radio { channel_num = 3 },
                radio { override_frequency = 915.5f },
            )
        val unsupported = AppResult.Err(AppError.ChannelLinkUnsupported)
        radios.forEach { assertEquals(unsupported, links.read(link(pack, radio = it)), it.toString()) }
        assertEquals(unsupported, links.read(link(channel("Pack", key.toByteString()) { use_aead = true })))
    }

    @Test
    fun `other texts, and links that are not whole`() {
        listOf("", "PAWTRACE1:ABC", "https://example.org/e/#CgcSAQE", "https://meshtastic.org/v/#CgcSAQE").forEach {
            assertNull(links.read(it), it)
        }
        listOf("https://meshtastic.org/e/", "https://meshtastic.org/e/#", "https://meshtastic.org/e/#!!!").forEach {
            assertEquals(AppResult.Err(AppError.DocumentUnreadable), links.read(it), it)
        }
    }
}
