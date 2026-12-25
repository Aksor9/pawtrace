package org.pawtrace.core.maps.importing

import android.content.Context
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
import org.robolectric.Robolectric
import java.io.File
import java.io.RandomAccessFile
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

@RunWith(AndroidJUnit4::class)
class ContentTextFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val files = ContentTextFiles(ContentFiles(context, Dispatchers.IO))

    private suspend fun read(file: File): AppResult<String> {
        Robolectric.setupContentProvider(ContentMapImporterTest.OtherApp::class.java, "other.app")
        return files.read("content://other.app${file.path}")
    }

    @Test
    fun `the text comes as it is, without the mark of Windows`() =
        runTest {
            val text = """{"name":"Peña Ñ 🐕"}""" + "x".repeat(50_000)
            assertEquals(AppResult.Ok(text), read(folder.newFile("a.geojson").apply { writeText(text) }))
            assertEquals(AppResult.Ok("{}"), read(folder.newFile("b.geojson").apply { writeText("\uFEFF{}") }))
        }

    @Test
    fun `a film is not read whole`() =
        runTest {
            val film = folder.newFile("film.mp4")
            RandomAccessFile(film, "rw").use { it.setLength(3L shl 30) }
            assertEquals(AppResult.Err(AppError.FileTooBig), read(film))
        }

    @Test
    fun `what the app writes takes the place of what there was`() =
        runTest {
            Robolectric.setupContentProvider(ContentMapImporterTest.OtherApp::class.java, "other.app")
            val file = folder.newFile("group.json").apply { writeText("x".repeat(100)) }
            assertEquals(AppResult.Ok(Unit), files.write("content://other.app${file.path}", "Peña 🐕"))
            assertEquals("Peña 🐕", file.readText())
            val gone = files.write("content://other.app${folder.root}/gone.json", "{}")
            assertIs<AppResult.Err>(gone)
            assertIs<AppResult.Err>(files.write("", "{}"))
        }

    @Test
    fun `an image is written as it is`() =
        runTest {
            Robolectric.setupContentProvider(ContentMapImporterTest.OtherApp::class.java, "other.app")
            val file = folder.newFile("card.png").apply { writeText("x".repeat(1_000)) }
            val image = ByteArray(500) { (it * 7).toByte() }
            val images = ContentBinaryFiles(ContentFiles(context, Dispatchers.IO))
            assertEquals(AppResult.Ok(Unit), images.write("content://other.app${file.path}", image))
            assertContentEquals(image, file.readBytes())
            assertIs<AppResult.Err>(images.write("", image))
        }

    @Test
    fun `a long file goes line by line in both ways`() =
        runTest {
            Robolectric.setupContentProvider(ContentMapImporterTest.OtherApp::class.java, "other.app")
            val address = "content://other.app${folder.newFile("backup.jsonl").path}"
            val lines = List(5_000) { "Línea $it 🐕" }
            assertEquals(
                AppResult.Ok(Unit),
                files.write(address) { output ->
                    lines.forEach { output.write("$it\n") }
                    AppResult.Ok(Unit)
                },
            )

            val read = mutableListOf<String>()
            assertEquals(
                AppResult.Ok(Unit),
                files.readLines(address, maxLength = 20) {
                    AppResult.Ok(Unit).also { _ ->
                        read +=
                            it
                    }
                },
            )
            assertEquals(lines, read)
            assertEquals(
                AppResult.Err(AppError.FileTooBig),
                files.readLines(address, maxLength = 5) { AppResult.Ok(Unit) },
            )
        }

    @Test
    fun `whoever reads or writes can stop`() =
        runTest {
            Robolectric.setupContentProvider(ContentMapImporterTest.OtherApp::class.java, "other.app")
            val file = folder.newFile("backup.jsonl").apply { writeText("one\r\ntwo\nthree") }
            val address = "content://other.app${file.path}"
            val read = mutableListOf<String>()
            val stop = AppResult.Err(AppError.DocumentUnreadable)
            val result =
                files.readLines(address, maxLength = 20) {
                    read += it
                    if (it == "two") stop else AppResult.Ok(Unit)
                }
            assertEquals(stop, result)
            assertEquals(listOf("one", "two"), read)
            assertEquals(stop, files.write(address) { stop })
        }

    @Test
    fun `a film has no lines`() =
        runTest {
            Robolectric.setupContentProvider(ContentMapImporterTest.OtherApp::class.java, "other.app")
            val film = folder.newFile("film.mp4")
            RandomAccessFile(film, "rw").use { it.setLength(3L shl 30) }
            val result = files.readLines("content://other.app${film.path}", maxLength = 1_000) { AppResult.Ok(Unit) }
            assertEquals(AppResult.Err(AppError.FileTooBig), result)
        }

    @Test
    fun `a file can be gone`() =
        runTest {
            val gone = assertIs<AppResult.Err>(read(File(folder.root, "gone.geojson")))
            assertIs<AppError.NotFound>(gone.error)
        }
}
