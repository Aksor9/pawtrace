plugins {
    id("pawtrace.kotlin.jvm")
}

pawtraceQuality {
    minCoverage = 80
}

dependencies {
    api(libs.coroutines.core)
}
