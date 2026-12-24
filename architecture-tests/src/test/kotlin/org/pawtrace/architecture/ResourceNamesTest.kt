package org.pawtrace.architecture

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Android merges the resources of every module into one table. If two modules use the same name, one text
 * replaces the other in the whole app, and the tests of each module do not see it.
 */
class ResourceNamesTest {
    private val root = File(System.getProperty("pawtrace.root"))
    private val valueTypes =
        listOf(
            "string",
            "plurals",
            "string-array",
            "integer-array",
            "array",
            "color",
            "dimen",
            "style",
            "bool",
            "integer",
        )
    private val valueName = Regex("""<(${valueTypes.joinToString("|")})\s[^>]*name="([^"]+)"""")

    private fun sharedNamesIn(root: File): Map<String, Set<String>> =
        listOf("app", "core", "feature")
            .map(root::resolve)
            .filter(File::exists)
            .flatMap { dir -> dir.walk().onEnter { it.name != "build" }.filter(::isDefaultResource) }
            .flatMap { file -> namesIn(file).map { it to file.moduleIn(root) } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }
            .filterValues { it.size > 1 }

    /** Only the folders without qualifiers: the others, such as `values-es`, repeat their names. */
    private fun isDefaultResource(file: File): Boolean =
        file.isFile &&
            file.parentFile.parentFile.invariantSeparatorsPath
                .endsWith("src/main/res") &&
            '-' !in file.parentFile.name

    private fun namesIn(file: File): List<String> =
        if (file.parentFile.name == "values") {
            valueName.findAll(file.readText()).map { "${it.groupValues[1]}/${it.groupValues[2]}" }.toList()
        } else {
            listOf("${file.parentFile.name}/${file.nameWithoutExtension}")
        }

    private fun File.moduleIn(root: File) = relativeTo(root).invariantSeparatorsPath.substringBefore("/src/")

    @Test
    fun `no resource name is in two modules`() {
        assertTrue(root.resolve("app/src/main/res/values").exists(), "no resources found under $root")
        assertEquals(emptyMap(), sharedNamesIn(root))
    }

    @Test
    fun `a name in two modules is found, and its translations do not count`(
        @TempDir project: File,
    ) {
        fun write(
            path: String,
            text: String,
        ) = project.resolve(path).apply { parentFile.mkdirs() }.writeText(text)
        write("feature/map/src/main/res/values/strings.xml", """<string name="title">Map</string>""")
        write("feature/map/src/main/res/values-es/strings.xml", """<string name="title">Mapa</string>""")
        write("feature/map/src/main/res/values/plurals.xml", """<plurals name="animals"/>""")
        write(
            "feature/alerts/src/main/res/values/strings.xml",
            """<string translatable="false" name="title">A</string>""",
        )
        write("feature/alerts/src/main/res/drawable/ic_bell.xml", "<vector/>")
        write("core/design/src/main/res/drawable/ic_bell.xml", "<vector/>")
        assertEquals(
            mapOf(
                "string/title" to setOf("feature/map", "feature/alerts"),
                "drawable/ic_bell" to setOf("core/design", "feature/alerts"),
            ),
            sharedNamesIn(project),
        )
    }
}
