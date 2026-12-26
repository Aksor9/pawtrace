plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.gradle.android)
    implementation(libs.gradle.baselineprofile)
    implementation(libs.gradle.compose)
    implementation(libs.gradle.cyclonedx)
    implementation(libs.gradle.detekt)
    implementation(libs.gradle.hilt)
    implementation(libs.gradle.kotlin)
    implementation(libs.gradle.kover)
    implementation(libs.gradle.ksp)
    implementation(libs.gradle.licensee)
    implementation(libs.gradle.roborazzi)
    implementation(libs.gradle.room)
    implementation(libs.gradle.serialization)
    implementation(libs.gradle.spotless)
}
