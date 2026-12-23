plugins {
    id("pawtrace.kotlin.jvm")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    api(project(":core:model"))
}
