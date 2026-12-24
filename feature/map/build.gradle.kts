plugins {
    id("pawtrace.android.feature")
    id("pawtrace.screenshots")
}

dependencies {
    implementation(project(":core:map-ui"))
    implementation(libs.activity.compose)

    testImplementation(testFixtures(project(":core:designsystem")))
}
