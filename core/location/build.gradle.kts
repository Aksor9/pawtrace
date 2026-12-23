plugins {
    id("pawtrace.android.library")
}

dependencies {
    api(project(":core:domain"))

    testImplementation(project(":core:testing"))
}
