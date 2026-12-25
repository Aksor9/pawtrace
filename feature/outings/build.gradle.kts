plugins {
    id("pawtrace.android.feature")
    id("pawtrace.screenshots")
    id("org.jetbrains.kotlin.plugin.serialization")
}

dependencies {
    implementation(project(":core:map-ui"))
    implementation(libs.activity.compose)
    implementation(libs.serialization.json)

    testImplementation(libs.lifecycle.runtime.testing)
    testImplementation(testFixtures(project(":core:designsystem")))
}
