package org.pawtrace.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FilePhotoLoaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val loader = FilePhotoLoader(DefaultDispatcherProvider())

    private fun photo(
        width: Int,
        height: Int,
    ): String {
        val file = folder.newFile()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
        return Uri.fromFile(file).toString()
    }

    @Test
    fun `it reads no more than the screen needs, and never less`() =
        runTest {
            val photo = photo(width = 1024, height = 768)
            assertEquals(
                IntSize(256, 192),
                assertNotNull(loader.load(photo, side = 150)).let { IntSize(it.width, it.height) },
            )
            assertEquals(1024, assertNotNull(loader.load(photo, side = 2000)).width)
        }

    @Test
    fun `it reads each photo once`() =
        runTest {
            val photo = photo(width = 100, height = 100)
            assertSame(loader.load(photo, side = 50), loader.load(photo, side = 50))
        }

    @Test
    fun `a photo that is not there is no photo`() =
        runTest {
            val missing = Uri.fromFile(folder.root.resolve("nala.jpg"))
            assertNull(loader.load(missing.toString(), side = 50))
        }
}
