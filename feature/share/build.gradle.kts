plugins {
    id("pawtrace.android.feature")
    id("pawtrace.screenshots")
}

dependencies {
    implementation(libs.activity.compose)
    implementation(libs.camera.compose)
    implementation(libs.camera.lifecycle)
    implementation(libs.zxing.core)
    // How CameraX reaches the camera of the phone.
    runtimeOnly(libs.camera.camera2)
    testImplementation(testFixtures(project(":core:designsystem")))
}
