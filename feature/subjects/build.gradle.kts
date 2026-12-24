plugins {
    id("pawtrace.android.feature")
    id("pawtrace.screenshots")
}

dependencies {
    implementation(libs.activity.compose)
    implementation(libs.serialization.json)

    testImplementation(testFixtures(project(":core:designsystem")))
}
