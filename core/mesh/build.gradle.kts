plugins {
    id("pawtrace.android.library")
}

pawtraceQuality {
    minCoverage = 80
}

/** Address of a node with the real firmware, for example `127.0.0.1:4403` (docs/COMPATIBILITY.md). */
val firmwareNode = providers.gradleProperty("pawtrace.firmwareNode")

/** Address of another one in the same network, which does the work of a collar. */
val firmwareCollar = providers.gradleProperty("pawtrace.firmwareCollar")

android.testOptions.unitTests.all { test ->
    val node = firmwareNode.orNull
    val collar = firmwareCollar.orNull
    // They need one node or two, so they are not part of `check`.
    if (node == null || collar != null) test.filter.excludeTestsMatching("*.RealFirmwareTest")
    if (node == null || collar == null) test.filter.excludeTestsMatching("*.RemoteFirmwareTest")
    node?.let { test.systemProperty("pawtrace.firmwareNode", it) }
    collar?.let { test.systemProperty("pawtrace.firmwareCollar", it) }
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.meshtastic.sdk)

    testImplementation(project(":core:testing"))
}
