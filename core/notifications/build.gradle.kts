plugins {
    id("pawtrace.android.library")
}

dependencies {
    implementation(project(":core:domain"))

    testImplementation(project(":core:testing"))
}
