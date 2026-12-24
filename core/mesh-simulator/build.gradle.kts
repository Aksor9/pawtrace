plugins {
    id("pawtrace.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.serialization.json)

    testImplementation(project(":core:testing"))
}
