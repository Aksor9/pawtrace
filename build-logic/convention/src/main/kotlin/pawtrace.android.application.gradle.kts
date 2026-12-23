plugins {
    id("com.android.application")
    id("pawtrace.quality")
    id("pawtrace.test.android")
}

android {
    configureAndroid(this)
    defaultConfig {
        applicationId = "$BASE_PACKAGE.app"
        targetSdk = version("targetSdk").toInt()
    }
    lint {
        checkDependencies = true
    }
}

kotlin {
    jvmToolchain(version("jdk").toInt())
    compilerOptions {
        allWarningsAsErrors = true
    }
}
