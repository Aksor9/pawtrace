plugins {
    id("pawtrace.mutation")
    id("org.jetbrains.kotlin.plugin.serialization")
}

pawtraceQuality {
    minCoverage = 80
}

pawtraceMutation {
    minScore = 72
    // Whole days of two phones, which would take hours.
    excludedTests.add("org.pawtrace.core.domain.interval.TwoPhonesTest")
}

dependencies {
    api(project(":core:common"))
    api(project(":core:geo"))
    api(project(":core:model"))
    implementation(libs.serialization.json)

    testImplementation(project(":core:testing"))
}
