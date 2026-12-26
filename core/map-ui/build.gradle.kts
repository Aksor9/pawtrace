plugins {
    id("pawtrace.android.library")
    id("pawtrace.android.compose")
    id("pawtrace.instrumented")
    id("pawtrace.screenshots")
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:domain"))
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.maplibre) {
        // The map only reads local files, so it does not need an HTTP client: see LocalOnly.
        exclude(group = "com.squareup.okhttp3")
    }
    implementation(libs.serialization.json)

    testImplementation(testFixtures(project(":core:designsystem")))
    testImplementation(libs.lifecycle.runtime.testing)
}
