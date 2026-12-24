plugins {
    id("pawtrace.android.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// The file that the project publishes is also the one that comes with the app.
android.sourceSets["main"].assets.srcDir(rootProject.file("catalog"))

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.work.runtime)

    testImplementation(project(":core:testing"))
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.work.testing)
}

// The tests leave there the maps that they write, and CI checks them with the official tool.
tasks.withType<Test>().configureEach {
    outputs.dir(layout.buildDirectory.dir("pmtiles")).withPropertyName("writtenMaps")
}
