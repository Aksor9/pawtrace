plugins {
    id("pawtrace.android.library")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    implementation(project(":core:domain"))
}
