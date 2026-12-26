package org.pawtrace.architecture

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals

/** `docs/TRACEABILITY.md` says which tests verify each requirement, and here it says the truth. */
class TraceabilityTest {
    private val root = File(System.getProperty("pawtrace.root"))

    /** The cells of the rows that begin with a requirement. */
    private fun rows(file: String): Map<String, List<String>> =
        root
            .resolve(file)
            .readLines()
            .filter { REQUIREMENT.containsMatchIn(it) }
            .map { line -> line.trim('|', ' ').split(" | ").map(String::trim) }
            .associate { it.first() to it.drop(1) }

    private val asked = rows("docs/SDD.md")
    private val verified = rows("docs/TRACEABILITY.md")

    /** In the SDD, the quality requirements have a category instead of a priority. */
    private fun priorityOf(cells: List<String>): String = cells[1].takeIf { it in PRIORITIES } ?: QUALITY

    private val sources: Map<String, List<File>> =
        listOf("app", "core", "feature", "e2e", "build-logic", "architecture-tests")
            .flatMap { root.resolve(it).walk().onEnter { folder -> folder.name != "build" } }
            .filter { it.name.endsWith("Test.kt") }
            .groupBy { it.name.removeSuffix(".kt") }

    private fun exists(
        name: String,
        test: String,
    ): Boolean =
        sources[name].orEmpty().any { file ->
            val text = file.readText()
            test.isEmpty() || "fun `$test`(" in text || "fun $test(" in text
        }

    @Test
    fun `every requirement of the design is there with its priority`() {
        assertEquals(asked.mapValues { priorityOf(it.value) }, verified.mapValues { it.value.first() })
    }

    @Test
    fun `the tests that it names exist`() {
        val missing =
            verified.flatMap { (id, cells) ->
                TEST
                    .findAll(cells.last())
                    .filterNot { exists(it.groupValues[1], it.groupValues[2]) }
                    .map { "$id: ${it.value}" }
            }
        assertEquals(emptyList(), missing)
    }

    @Test
    fun `nothing that the app must or should do is without a test`() {
        val untested =
            verified.filterValues { cells -> cells.first() in setOf("M", "S") && !TEST.containsMatchIn(cells.last()) }
        assertEquals(emptySet(), untested.keys)
    }

    private companion object {
        val REQUIREMENT = Regex("""^\| R(F|NF)-[A-Z0-9]+-\d+ \|""")
        val TEST = Regex("""`(\w+Test)(?:: ([^`]+))?`""")
        val PRIORITIES = setOf("M", "S", "C")
        const val QUALITY = "Quality"
    }
}
