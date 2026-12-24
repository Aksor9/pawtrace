package org.pawtrace.architecture

import com.lemonappdev.konsist.api.Konsist
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArchitectureTest {
    private val root = File(System.getProperty("pawtrace.root"))

    private fun modulesIn(root: File): Map<String, File> =
        listOf("app", "core", "feature")
            .map(root::resolve)
            .filter(File::exists)
            .flatMap { dir -> dir.walk().maxDepth(1).filter { it.resolve("build.gradle.kts").exists() } }
            .associateBy { ":" + it.relativeTo(root).invariantSeparatorsPath.replace('/', ':') }

    private fun violationsIn(root: File): List<String> =
        modulesIn(root).flatMap { (module, dir) ->
            val dependencies =
                ArchitectureRules.dependenciesOf(dir.resolve("build.gradle.kts").readText()).mapNotNull { dependency ->
                    ArchitectureRules.moduleViolation(module, dependency)?.let { "$module -> $dependency: $it" }
                }
            val sources = dir.resolve("src")
            val imports =
                if (sources.exists()) Konsist.scopeFromExternalDirectory(sources.path).imports else emptyList()
            dependencies +
                imports.mapNotNull { import ->
                    ArchitectureRules
                        .importViolation(
                            module,
                            import.name,
                            import.containingFile.packagee
                                ?.name
                                .orEmpty(),
                        )?.let { "$module imports ${import.name}: $it" }
                }
        }

    @Test
    fun `the project respects every rule`() {
        assertTrue(modulesIn(root).containsKey(":core:domain"), "no modules found under $root")
        assertEquals(emptyList(), violationsIn(root))
    }

    @Test
    fun `forbidden dependencies and imports in a real module are found`(
        @TempDir project: File,
    ) {
        project.resolve("core/domain/src/main/kotlin").mkdirs()
        project.resolve("core/domain/build.gradle.kts").writeText("""api(project(":core:database"))""")
        project.resolve("core/domain/src/main/kotlin/Bad.kt").writeText("import android.content.Context")
        project.resolve("core/maps/src/main/kotlin").mkdirs()
        project.resolve("core/maps/build.gradle.kts").writeText("")
        project
            .resolve("core/maps/src/main/kotlin/Bad.kt")
            .writeText("package org.pawtrace.core.maps.pmtiles\n\nimport android.content.Context")
        assertEquals(3, violationsIn(project).size)
    }

    @Test
    fun `module rules reject what the SDD forbids and accept what it allows`() {
        assertNotNull(ArchitectureRules.moduleViolation(":feature:map", ":feature:alerts"))
        assertNotNull(ArchitectureRules.moduleViolation(":feature:map", ":core:database"))
        assertNotNull(ArchitectureRules.moduleViolation(":core:domain", ":core:testing"))
        assertNull(ArchitectureRules.moduleViolation(":app", ":core:database"))
        assertNull(ArchitectureRules.moduleViolation(":feature:map", ":core:domain"))
    }

    @Test
    fun `import rules reject what the SDD forbids and accept what it allows`() {
        assertNotNull(ArchitectureRules.importViolation(":core:geo", "org.maplibre.android.maps.MapView"))
        assertNotNull(ArchitectureRules.importViolation(":core:location", "com.google.android.gms.location.Priority"))
        assertNotNull(ArchitectureRules.importViolation(":core:database", "org.meshtastic.proto.Position"))
        assertNotNull(
            ArchitectureRules.importViolation(":core:maps", "android.util.Log", "org.pawtrace.core.maps.pmtiles"),
        )
        assertNull(ArchitectureRules.importViolation(":core:maps", "android.util.Log", "org.pawtrace.core.maps"))
        assertNull(ArchitectureRules.importViolation(":core:mesh", "org.meshtastic.proto.Position"))
        assertNull(ArchitectureRules.importViolation(":core:domain", "kotlinx.coroutines.flow.Flow"))
    }
}
