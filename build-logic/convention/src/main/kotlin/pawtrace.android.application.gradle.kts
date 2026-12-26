import org.cyclonedx.model.Component

plugins {
    id("com.android.application")
    id("pawtrace.quality")
    id("pawtrace.test.android")
    id("app.cash.licensee")
    id("org.cyclonedx.bom")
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
    // An encrypted block for Google Play, that nobody else can read or build again.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// What the version for users is made of (S14-T08).
tasks.cyclonedxDirectBom {
    includeConfigs = listOf("releaseRuntimeClasspath")
    projectType = Component.Type.APPLICATION
    componentName = "pawtrace"
    componentVersion = releaseVersion().name
    includeBuildSystem = false
    includeBuildEnvironment = false
}

// Only licenses that go with GPL-3.0 (SDD §15.4). Another one makes `check` fail.
licensee {
    allow("Apache-2.0")
    allow("BSD-2-Clause")
    allow("BSD-3-Clause")
    allow("MIT")
    allowUrl("https://www.gnu.org/licenses/gpl-3.0.html") {
        because("GPL-3.0, as the libraries of Meshtastic write it")
    }
    bundleAndroidAsset = true
    androidAssetReportPath = "legal/libraries.json"
}

kotlin {
    jvmToolchain(version("jdk").toInt())
    compilerOptions {
        allWarningsAsErrors = true
    }
}
