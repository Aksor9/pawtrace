plugins {
    id("pawtrace.kotlin.jvm")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    implementation(project(":core:domain"))
}
