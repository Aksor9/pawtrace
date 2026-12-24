plugins {
    id("com.android.test")
    id("pawtrace.quality")
}

android {
    configureAndroid(this)
    defaultConfig {
        targetSdk = version("targetSdk").toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // The tests run in their own process, so they survive the death of the one of the app.
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

kotlin {
    jvmToolchain(version("jdk").toInt())
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    "implementation"(library("androidx-test-core"))
    "implementation"(library("androidx-test-junit"))
    "implementation"(library("androidx-test-runner"))
    "implementation"(library("kotlin-test"))
}
