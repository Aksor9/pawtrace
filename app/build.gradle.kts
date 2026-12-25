plugins {
    id("pawtrace.android.application")
    id("pawtrace.android.compose")
    id("pawtrace.hilt")
    id("pawtrace.instrumented")
    id("pawtrace.screenshots")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    defaultConfig {
        versionCode = 1
        versionName = "0.0.1"
    }
    buildFeatures {
        buildConfig = true
    }
    // The user can choose another language than that of the phone.
    bundle.language.enableSplit = false
}

dependencies {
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
