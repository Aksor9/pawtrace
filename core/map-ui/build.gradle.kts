plugins {
    id("pawtrace.android.library")
    id("pawtrace.android.compose")
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:domain"))
}
