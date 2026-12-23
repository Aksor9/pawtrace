plugins {
    id("pawtrace.android.library")
    id("pawtrace.android.compose")
    id("pawtrace.screenshots")
}

dependencies {
    implementation(project(":core:domain"))
}
