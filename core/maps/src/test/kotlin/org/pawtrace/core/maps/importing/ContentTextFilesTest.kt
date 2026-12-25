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
import kotlin.test.assertEquals
import kotlin.test.assertIs

@RunWith(AndroidJUnit4::class)
class ContentTextFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val files = ContentTextFiles(context, Dispatchers.IO)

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
    fun `a file can be gone`() =
        runTest {
            val gone = assertIs<AppResult.Err>(read(File(folder.root, "gone.geojson")))
            assertIs<AppError.NotFound>(gone.error)
        }
}
