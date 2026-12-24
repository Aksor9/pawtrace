package org.pawtrace.architecture

/** The dependency rules of SDD §8.2, as pure functions so that each can be shown to fail. */
object ArchitectureRules {
    private val pureModules = setOf(":core:common", ":core:model", ":core:geo", ":core:domain")
    private val adapters =
        setOf(
            ":core:mesh",
            ":core:database",
            ":core:datastore",
            ":core:maps",
            ":core:location",
            ":core:notifications",
        )

    /** Parts of an adapter that are pure Kotlin too, so that they are easy to test and to move (SDD §12.2). */
    private val purePackages = setOf("org.pawtrace.core.maps.pmtiles")
    private val platformPackages =
        listOf("android.", "androidx.", "org.maplibre.", "com.mapbox.", "org.meshtastic.", "com.geeksville.mesh.")
    private val projectDependency = Regex("""project\(\s*"([^"]+)"\s*\)""")

    /** Module paths that the production code of a build file depends on; tests may use any module. */
    fun dependenciesOf(buildFile: String): Set<String> =
        buildFile
            .lines()
            .filterNot { it.trim().startsWith("test") || it.trim().startsWith("androidTest") }
            .flatMap(projectDependency::findAll)
            .map { it.groupValues[1] }
            .toSet()

    fun moduleViolation(
        module: String,
        dependency: String,
    ): String? =
        when {
            module.startsWith(":feature:") && dependency.startsWith(":feature:") -> "a feature depends on a feature"
            module != ":app" && dependency in adapters -> "only :app knows the adapters"
            module in pureModules && dependency !in pureModules -> "the domain depends on an outer layer"
            else -> null
        }

    /** @param inPackage the package of the file that imports. */
    fun importViolation(
        module: String,
        import: String,
        inPackage: String = "",
    ): String? =
        when {
            import.startsWith("com.google.android.gms") -> "Google Play Services is forbidden (ADR-007)"
            module in pureModules && platformPackages.any(import::startsWith) -> "the domain is pure Kotlin"
            inPackage in purePackages && platformPackages.any(import::startsWith) -> "this package is pure Kotlin"
            module != ":core:mesh" && import.startsWith("org.meshtastic.") -> "Meshtastic types stay in :core:mesh"
            else -> null
        }
}
