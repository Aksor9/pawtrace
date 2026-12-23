plugins {
    id("pawtrace.android.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.datastore)
    implementation(libs.serialization.json)

    testImplementation(project(":core:testing"))
}
