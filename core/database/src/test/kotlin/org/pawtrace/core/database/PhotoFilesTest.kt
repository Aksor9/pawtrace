package org.pawtrace.core.database

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.testing.contract.PhotoBench
import org.pawtrace.core.testing.contract.PhotoStoreContract
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val own by lazy { File(folder.root, "photos") }
    private val photos by lazy { PhotoFiles(context.contentResolver, own, Dispatchers.IO) }

    /** The left half is red and the right one is blue. */
    private fun picture(
        width: Int,
        height: Int,
        name: String = "picture.jpg",
        exif: ExifInterface.() -> Unit = {},
    ): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        Canvas(bitmap).drawRect(0f, 0f, width / 2f, height.toFloat(), Paint().apply { color = Color.RED })
        val file = File(folder.root, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file).apply(exif).saveAttributes()
        return Uri.fromFile(file).toString()
    }

    private fun String.file() = File(assertNotNull(Uri.parse(this).path))

    private suspend fun added(picture: String): Pair<Bitmap, ExifInterface> {
        val file = assertNotNull(photos.add(picture).getOrNull()).file()
        return assertNotNull(BitmapFactory.decodeFile(file.path)) to ExifInterface(file)
    }

    @Test
    fun `it meets the contract`() {
        val cases =
            PhotoStoreContract.cases {
                object : PhotoBench {
                    override val photos = this@PhotoFilesTest.photos
                    override val picture = picture(40, 30)
                    override val text =
                        Uri.fromFile(File(folder.root, "notes.txt").apply { writeText("Not a picture") }).toString()

                    override fun exists(photo: String) = photo.file().exists()
                }
            }
        cases.forEach {
            it.run()
            own.deleteRecursively()
        }
    }

    @Test
    fun `a large picture gets smaller, and a small one stays`() =
        runTest {
            val (large, _) = added(picture(3000, 1500))
            assertEquals(1024 to 512, large.width to large.height)
            val (small, _) = added(picture(40, 30))
            assertEquals(40 to 30, small.width to small.height)
        }

    /** A photo in portrait, as the phones save it. */
    @Test
    fun `it is upright, and says nothing about where or when it was taken`() =
        runTest {
            val source =
                picture(400, 200) {
                    setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                    setLatLong(42.6315, 0.6577)
                    setAttribute(ExifInterface.TAG_DATETIME, "2026:01:01 10:00:00")
                }
            assertNotNull(ExifInterface(source.file()).latLong)
            val (photo, exif) = added(source)
            assertEquals(200 to 400, photo.width to photo.height)
            // What was on the left is now at the top.
            assertTrue(photo.getPixel(100, 100).let { Color.red(it) > Color.blue(it) })
            assertTrue(photo.getPixel(100, 300).let { Color.blue(it) > Color.red(it) })
            assertEquals(null, exif.latLong)
            assertFalse(exif.hasAttribute(ExifInterface.TAG_DATETIME))
            assertEquals(0, exif.rotationDegrees)
        }

    @Test
    fun `a full phone is an error, not an exception`() =
        runTest {
            val source = picture(40, 30)
            // A file is where the folder should be, so nothing can be written there.
            own.writeText("")
            assertEquals(AppResult.Err(AppError.Storage("save photo")), photos.add(source))
        }

    /** The demo leaves no trace. */
    @Test
    fun `the photos of a storage in memory go with it`() =
        runTest {
            val storage = PawTraceStorage.openInMemory(context, Dispatchers.IO)
            val photo = assertNotNull(storage.photos.add(picture(40, 30)).getOrNull()).file()
            assertTrue(photo.exists())
            storage.close()
            assertFalse(photo.exists())
        }
}
