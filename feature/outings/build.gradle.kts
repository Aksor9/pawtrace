plugins {
    id("pawtrace.android.feature")
    id("pawtrace.screenshots")
    id("org.jetbrains.kotlin.plugin.serialization")
}

dependencies {
    implementation(libs.activity.compose)
    implementation(libs.serialization.json)

    testImplementation(testFixtures(project(":core:designsystem")))
}
