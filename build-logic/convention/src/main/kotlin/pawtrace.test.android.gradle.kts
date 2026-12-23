// Robolectric runs on JUnit 4; pure Kotlin modules use JUnit Jupiter (pawtrace.test.jvm).
dependencies {
    "testImplementation"(library("androidx-test-core"))
    "testImplementation"(library("androidx-test-junit"))
    "testImplementation"(library("coroutines-test"))
    "testImplementation"(library("kotlin-test"))
    "testImplementation"(library("robolectric"))
    "testImplementation"(library("turbine"))
}

// Gradle fails when it finds no tests, which is right only for modules that already have some.
val hasTests = layout.projectDirectory.dir("src/test").asFile.exists()
tasks.withType<Test>().configureEach {
    failOnNoDiscoveredTests = hasTests
}
