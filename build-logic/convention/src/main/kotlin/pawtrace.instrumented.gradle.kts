import com.android.build.api.dsl.CommonExtension

// Tests that need a real Android: `connectedDebugAndroidTest` runs them in an emulator (SDD §16.1).
extensions.configure<CommonExtension>("android") {
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
}

dependencies {
    "androidTestImplementation"(platform(library("compose-bom")))
    "androidTestImplementation"(library("compose-ui-test-junit4"))
    "androidTestImplementation"(library("androidx-test-core"))
    "androidTestImplementation"(library("androidx-test-junit"))
    "androidTestImplementation"(library("androidx-test-runner"))
    "androidTestImplementation"(library("kotlin-test"))
}
