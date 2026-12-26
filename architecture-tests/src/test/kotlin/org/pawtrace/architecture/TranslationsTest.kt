package org.pawtrace.architecture

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * English and Spanish are complete (RNF-I18N-02), and the languages of the community are good enough to be published
 * (docs/TRANSLATIONS.md).
 */
class TranslationsTest {
    private val root = File(System.getProperty("pawtrace.root"))
    private val languages = tagsIn(root.resolve("core/designsystem/src/main/res/xml/locales_config.xml"))
    private val text = Regex("""<(string|plurals)\s([^>]*)>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
    private val name = Regex("""name="([^"]+)"""")
    private val placeholder = Regex("""%(\d+\$)?[-,+0 #(]*[\d.]*[a-zA-Z]""")

    /** Of the folder without a qualifier. */
    private val base = "en"

    /** Those that every new text needs. */
    private val complete = listOf("es")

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
            for (language in complete) {
                val file = module.resolve("values-$language/strings.xml")
                assertTrue(file.exists(), "$file is missing")
                assertEquals(original, textsIn(file), "$file")
            }
        }
    }

    /** A gap too many closes the app when it writes the text. */
    @Test
    fun `no translation has other gaps to fill in`() {
        for (module in modules) {
            val original = textsIn(module.resolve("values/strings.xml"))
            for ((language, texts) in translationsOf(module)) {
                val wrong = texts.filter { (name, gaps) -> original[name] != gaps }
                assertEquals(emptyMap(), wrong, "$module in $language")
            }
        }
    }

    @Test
    fun `only the languages with almost all the texts are published`() {
        assertTrue(languages.containsAll(complete + base))
        val total = modules.sumOf { textsIn(it.resolve("values/strings.xml")).size }
        for (language in languages - base) {
            val translated = modules.sumOf { translationsOf(it)[language].orEmpty().size }
            assertTrue(translated * PERCENT >= total * ENOUGH, "$language has $translated texts of $total")
        }
    }

    private fun translationsOf(module: File): Map<String, Map<String, Set<String>>> =
        module
            .listFiles()
            .orEmpty()
            .filter { it.name.startsWith("values-") && it.resolve("strings.xml").exists() }
            .associate { it.name.removePrefix("values-") to textsIn(it.resolve("strings.xml")) }

    private companion object {
        const val PERCENT = 100
        const val ENOUGH = 90
    }
}
