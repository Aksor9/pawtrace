plugins {
    id("pawtrace.kotlin.jvm")
}

dependencies {
    testImplementation(libs.konsist)
}

tasks.test {
    // The test reads the sources and build files of every module.
    val root = rootProject.layout.projectDirectory
    systemProperty("pawtrace.root", root.asFile.path)
    inputs
        .files(
            root.asFileTree.matching {
                include("app/**", "core/**", "feature/**", "e2e/**", "build-logic/**", "docs/**", "fastlane/**")
                exclude("**/build/**")
            },
        ).withPropertyName("projectSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
