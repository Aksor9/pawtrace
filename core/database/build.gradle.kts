plugins {
    id("pawtrace.android.library")
    id("pawtrace.room")
}

dependencies {
    implementation(project(":core:domain"))
}
