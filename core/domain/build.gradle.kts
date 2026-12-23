plugins {
    id("pawtrace.kotlin.jvm")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    api(project(":core:common"))
    api(project(":core:geo"))
    api(project(":core:model"))
}
