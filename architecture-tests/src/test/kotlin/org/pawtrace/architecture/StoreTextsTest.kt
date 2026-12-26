package org.pawtrace.architecture

import org.junit.jupiter.api.Test
import java.io.File
import java.util.Properties
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What F-Droid and GitHub show about the version that comes next (docs/RELEASES.md). */
class StoreTextsTest {
    private val root = File(System.getProperty("pawtrace.root"))
    private val languages =
        root
            .resolve("fastlane/metadata/android")
            .listFiles()
            .orEmpty()
            .filter(File::isDirectory)
    private val version = Properties().apply { root.resolve("app/version.properties").reader().use(::load) }

    /** The most characters that each one can have. */
    private val limits =
        mapOf(
            "title.txt" to 50,
            "short_description.txt" to 80,
            "full_description.txt" to 4_000,
            "changelogs/${version.getProperty("code")}.txt" to 500,
        )

    @Test
    fun `each language says what the app is and what is new`() {
        assertEquals(setOf("en-US", "es-ES"), languages.map { it.name }.toSet())
        for ((name, limit) in limits) {
            for (language in languages) {
                val file = language.resolve(name)
                assertTrue(file.exists(), "$file is missing")
                assertTrue(file.readText().trim().length in 1..limit, "$file is empty or has more than $limit")
            }
        }
    }

    @Test
    fun `the recipe of F-Droid is that of this version`() {
        val recipe = root.resolve("docs/fdroid/org.pawtrace.app.yml").readText()
        assertTrue("CurrentVersion: ${version.getProperty("name")}\n" in recipe)
        assertTrue("CurrentVersionCode: ${version.getProperty("code")}\n" in recipe)
    }
}
