plugins {
    id("pawtrace.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    api(project(":core:common"))
    api(project(":core:geo"))
    api(project(":core:model"))
    implementation(libs.serialization.json)

    testImplementation(project(":core:testing"))
}
