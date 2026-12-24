plugins {
    id("pawtrace.android.library")
    id("pawtrace.room")
    id("org.jetbrains.kotlin.plugin.serialization")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.exifinterface)
    implementation(libs.serialization.json)

    testImplementation(project(":core:testing"))
}
