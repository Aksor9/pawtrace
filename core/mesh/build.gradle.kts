plugins {
    id("pawtrace.android.library")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.meshtastic.sdk)

    testImplementation(project(":core:testing"))
}
