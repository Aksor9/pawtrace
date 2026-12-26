plugins {
    id("pawtrace.android.application")
    id("pawtrace.android.compose")
    id("pawtrace.hilt")
    id("pawtrace.instrumented")
    id("pawtrace.screenshots")
    id("androidx.baselineprofile")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val release = releaseVersion()

android {
    defaultConfig {
        versionCode = release.code
        versionName = release.name
    }
    signingConfigs {
        // From the secrets of the repository. Without them the version for users has no signature (docs/RELEASES.md).
        val keystore = providers.environmentVariable("PAWTRACE_KEYSTORE").orNull
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = providers.environmentVariable("PAWTRACE_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("PAWTRACE_KEY_ALIAS").get()
                keyPassword = storePassword
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    buildFeatures {
        buildConfig = true
    }
    // The user can choose another language than that of the phone.
    bundle.language.enableSplit = false
    // Without those of the libraries that the app does not speak.
    androidResources.localeFilters += appLanguages()
}

/** The same list that the app and the phone read. */
fun appLanguages(): List<String> {
    val file = rootProject.layout.projectDirectory.file("core/designsystem/src/main/res/xml/locales_config.xml")
    val text = providers.fileContents(file).asText.get()
    return Regex("android:name=\"([^\"]+)\"").findAll(text).map { it.groupValues[1] }.toList()
}

// What the app needs to start, for Android to compile it when it installs the app. See `:benchmark`.
baselineProfile {
    mergeIntoMain = true
    saveInSrc = true
}

dependencies {
    baselineProfile(project(":benchmark"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:domain"))
    implementation(project(":core:location"))
    implementation(project(":core:maps"))
    implementation(project(":core:mesh"))
    implementation(project(":core:mesh-simulator"))
    implementation(project(":core:notifications"))
    implementation(project(":feature:alerts"))
    implementation(project(":feature:diagnostics"))
    implementation(project(":feature:gateways"))
    implementation(project(":feature:map"))
    implementation(project(":feature:navigate"))
    implementation(project(":feature:offlinemaps"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:outings"))
    implementation(project(":feature:provisioning"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:share"))
    implementation(project(":feature:subjects"))
    implementation(libs.activity.compose)
    implementation(libs.hilt.viewmodel.compose)
    implementation(libs.lifecycle.process)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.serialization.json)
    implementation(libs.work.runtime)

    testImplementation(project(":core:testing"))
    testImplementation(libs.lifecycle.runtime.testing)
    testImplementation(libs.work.testing)
    testImplementation(testFixtures(project(":core:designsystem")))
}
