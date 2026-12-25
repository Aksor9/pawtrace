package org.pawtrace.feature.share

import org.junit.Test
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.domain.sharing.GroupPackage
import org.pawtrace.core.domain.sharing.GroupPackageFormat
import org.pawtrace.core.domain.sharing.QrText
import org.pawtrace.core.domain.sharing.SharedAnimal
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.feature.share.qr.QrCode
import org.pawtrace.feature.share.qr.QrReader
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class QrTest {
    /** What a camera gives: grey, with something else around, and each row longer than the picture. */
    private class Picture(
        val width: Int,
        val height: Int,
        dark: (x: Int, y: Int) -> Boolean,
    ) {
        val rowBytes = width + 24
        val brightness =
            ByteArray(rowBytes * (height - 1) + width) { index ->
                val x = index % rowBytes
                (if (x < width && dark(x, index / rowBytes)) DARK else LIGHT).toByte()
            }

        fun read() = QrReader().read(brightness, rowBytes, width, height)

        private companion object {
            const val DARK = 50
            const val LIGHT = 200
        }
    }

    /** @param side the points of each square, which the camera sees turned to one side. */
    private fun QrCode.photographed(
        side: Int,
        isInverted: Boolean = false,
    ): Picture {
        val points = size * side
        return Picture(points + 300, points + 80) { x, y ->
            val column = (y - 40) / side
            val row = (x - 100) / side
            val isInside = y >= 40 && x >= 100 && column < size && row < size
            if (isInside) isDark(column, row) != isInverted else isInverted
        }
    }

    /** With different keys, which is what takes room. */
    private fun textOf(animals: Int): String {
        val random = Random(1)
        val dog = Species(SpeciesId("dog"), "Perro", "dog", 45)
        val content =
            GroupPackage(
                GroupChannel("Montaña", Secret(random.nextBytes(32))),
                NetworkMode.SHARED,
                RadioPreset.LONG_FAST,
                listOf(dog),
                List(animals) {
                    val key = PublicKey(Base64.encode(random.nextBytes(32)))
                    val color = ColorArgb(0xFF00_0000L + random.nextInt(0xFF_FFFF))
                    SharedAnimal("Perra número $it", dog.id, color, "dog", NodeNum(random.nextLong(1L shl 32)), key)
                },
            )
        return QrText.of(GroupPackageFormat().write(content))
    }

    @Test
    fun `the camera of another phone reads the code`() {
        val text = textOf(animals = 2)
        val code = assertNotNull(QrCode.of(text))
        assertEquals(text, code.photographed(side = 4).read())
        assertEquals(text, code.photographed(side = 4, isInverted = true).read())
    }

    @Test
    fun `the codes of other apps have letters of all kinds`() {
        val text = "https://meshtastic.org/e/#CgUYAyIBAQ"
        assertEquals(text, assertNotNull(QrCode.of(text)).photographed(side = 5).read())
    }

    @Test
    fun `without a code there is nothing to read, and the next picture is read`() {
        assertNull(Picture(640, 480) { x, y -> (x / 20 + y / 20) % 2 == 0 }.read())
        assertNull(Picture(640, 480) { _, _ -> false }.read())
    }

    /** With a camera of 1080 points, in which the code takes most of the picture. */
    @Test
    fun `a code has room for a pack, but not for a flock`() {
        val pack = textOf(animals = 25)
        val code = assertNotNull(QrCode.of(pack))
        assertEquals(pack, code.photographed(side = 900 / code.size).read())
        assertNull(QrCode.of(textOf(animals = 40)))
        assertNull(QrCode.of(textOf(animals = 500)))
    }
}
