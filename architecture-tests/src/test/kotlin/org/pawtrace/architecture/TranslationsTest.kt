package org.pawtrace.architecture

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every language of the app is complete (RNF-I18N-02). Lint checks the texts of the languages that a module has, but
 * it does not know that a module has none of a language.
 */
class TranslationsTest {
    private val root = File(System.getProperty("pawtrace.root"))
    private val languages = tagsIn(root.resolve("core/designsystem/src/main/res/xml/locales_config.xml"))
    private val text = Regex("""<(string|plurals)\s([^>]*)>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
    private val name = Regex("""name="([^"]+)"""")
    private val placeholder = Regex("""%(\d+\$)?[-,+0 #(]*[\d.]*[a-zA-Z]""")

    /** Of the folder without a qualifier. */
    private val base = "en"

    private val modules: List<File> =
        listOf("app", "core", "feature")
            .map(root::resolve)
            .flatMap { dir -> dir.walk().onEnter { it.name != "build" }.filter { it.endsWith("src/main/res") } }
            .filter { it.resolve("values/strings.xml").exists() }

    private fun tagsIn(file: File): List<String> =
        Regex("""android:name="([^"]+)"""").findAll(file.readText()).map { it.groupValues[1] }.toList()

    /** What the texts of a file need to be filled in, by their name. */
    private fun textsIn(file: File): Map<String, Set<String>> =
        text
            .findAll(file.readText())
            .filter { "translatable=\"false\"" !in it.groupValues[2] }
            .associate { match ->
                val (_, attributes, content) = match.destructured
                val id = requireNotNull(name.find(attributes)).groupValues[1]
                id to placeholder.findAll(content.replace("%%", "")).map { it.value }.toSet()
            }

    @Test
    fun `every module has all its texts in every language, with the same gaps to fill in`() {
        assertTrue(modules.size > 1, "no texts found under $root")
        for (module in modules) {
            val original = textsIn(module.resolve("values/strings.xml"))
            for (language in languages - base) {
                val file = module.resolve("values-$language/strings.xml")
                assertTrue(file.exists(), "$file is missing")
                assertEquals(original, textsIn(file), "$file")
            }
        }
    }

    @Test
    fun `the list of languages has all those that are translated`() {
        val folders = modules.flatMap { it.listFiles().orEmpty().toList() }.map { it.name }
        val translated = folders.filter { it.startsWith("values-") }.map { it.removePrefix("values-") }
        assertEquals(languages.toSet(), translated.toSet() + base)
    }
}
