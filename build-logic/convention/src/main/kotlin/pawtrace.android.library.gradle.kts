plugins {
    id("com.android.library")
    id("pawtrace.quality")
    id("pawtrace.test.android")
}

android {
    configureAndroid(this)
}

kotlin {
    jvmToolchain(version("jdk").toInt())
    compilerOptions {
        allWarningsAsErrors = true
    }
}
