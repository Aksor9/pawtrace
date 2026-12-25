package org.pawtrace.app.legal

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.legal.ThirdPartyWork
import org.pawtrace.core.testing.ImmediateDispatchers
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** With the report of the real dependencies, so a new library without its license makes it fail. */
@RunWith(AndroidJUnit4::class)
class AssetLegalTextsTest {
    private val texts = AssetLegalTexts(ApplicationProvider.getApplicationContext(), ImmediateDispatchers)

    private fun works(): List<ThirdPartyWork> = runBlocking { assertNotNull(texts.works().getOrNull()) }

    private fun read(text: String) = runBlocking { texts.read(text) }

    @Test
    fun `the list has the libraries and what is not a library`() {
        val names = works().map { it.name }
        val expected =
            listOf("Material Design Icons", "Meshtastic Protobufs", "Noto Sans", "okhttp", "Vico", "ZXing Core")
        assertEquals(expected, names.filter { it in expected })
        assertEquals(works().distinctBy { it.name to it.version }, works())
    }

    @Test
    fun `each work has the text of its license`() {
        works().forEach { work ->
            assertTrue(work.licenses.isNotEmpty(), work.name)
            assertTrue((read(work.text) as? AppResult.Ok)?.value.orEmpty().isNotBlank(), work.toString())
        }
    }

    @Test
    fun `the licenses that ask for the names of the authors have them`() {
        val general = setOf("Apache-2.0", "GPL-3.0")
        val withAuthors = works().filterNot { general.containsAll(it.licenses) }
        assertTrue("MapLibre Android (OpenGL ES)" in withAuthors.map { it.name })
        val generalTexts = general.map(::textOf)
        assertEquals(emptyList(), withAuthors.filter { it.text in generalTexts })
    }

    @Test
    fun `the app carries its own license`() {
        val license = read(texts.appLicense).getOrNull().orEmpty()
        assertTrue("GNU GENERAL PUBLIC LICENSE" in license && "Version 3, 29 June 2007" in license)
    }

    @Test
    fun `a text that is not there is an error`() {
        assertEquals(AppResult.Err(AppError.Storage("licenses")), read("legal/none.txt"))
    }
}
