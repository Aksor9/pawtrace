plugins {
    id("pawtrace.android.feature")
    id("pawtrace.screenshots")
}

dependencies {
    testImplementation(testFixtures(project(":core:designsystem")))
}
