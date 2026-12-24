plugins {
    id("pawtrace.android.library")
    id("pawtrace.room")
    id("org.jetbrains.kotlin.plugin.serialization")
}

pawtraceQuality {
    minCoverage = 80
}

android {
    // The tests of the migrations create the old versions from their schemas.
    sourceSets.named("test") { assets.directories += "schemas" }
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.exifinterface)
    implementation(libs.serialization.json)

    testImplementation(project(":core:testing"))
    testImplementation(libs.room.testing)
}
