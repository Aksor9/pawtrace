plugins {
    id("pawtrace.android.endtoend")
    id("androidx.baselineprofile")
}

android {
    targetProjectPath = ":app"
}

dependencies {
    implementation(libs.androidx.benchmark.macro)
}
