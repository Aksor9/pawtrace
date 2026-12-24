plugins {
    id("pawtrace.android.library")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.okhttp)

    testImplementation(libs.okhttp.mockwebserver)
}

// The tests leave there the maps that they write, and CI checks them with the official tool.
tasks.withType<Test>().configureEach {
    outputs.dir(layout.buildDirectory.dir("pmtiles")).withPropertyName("writtenMaps")
}
