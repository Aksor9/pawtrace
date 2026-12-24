plugins {
    id("pawtrace.android.library")
}

pawtraceQuality {
    minCoverage = 80
}

/** Address of a node with the real firmware, for example `127.0.0.1:4403` (docs/COMPATIBILITY.md). */
val firmwareNode = providers.gradleProperty("pawtrace.firmwareNode")

android.testOptions.unitTests.all { test ->
    val address = firmwareNode.orNull
    // They need a node, so they are not part of `check`.
    if (address == null) test.filter.excludeTestsMatching("org.pawtrace.core.mesh.firmware.*")
    address?.let { test.systemProperty("pawtrace.firmwareNode", it) }
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.meshtastic.sdk)

    testImplementation(project(":core:testing"))
}
