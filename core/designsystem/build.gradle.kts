plugins {
    id("pawtrace.android.library")
    id("pawtrace.android.compose")
    id("pawtrace.screenshots")
}

android {
    // ScreenshotTest, for the modules with screens.
    testFixtures.enable = true
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.activity.compose)
    // The charts (SDD §14.6). Only this module knows it.
    implementation(libs.vico.compose)

    testFixturesImplementation(platform(libs.compose.bom))
    testFixturesImplementation(libs.activity.compose)
    testFixturesImplementation(libs.compose.material3)
    testFixturesImplementation(project(":core:domain"))
    testFixturesApi(libs.robolectric)
    testFixturesApi(libs.roborazzi)
    testFixturesApi(libs.roborazzi.compose)
}
