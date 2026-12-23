import com.android.build.api.dsl.CommonExtension

plugins {
    id("org.jetbrains.kotlin.plugin.compose")
}

extensions.configure<CommonExtension>("android") {
    buildFeatures.compose = true
}

dependencies {
    val bom = platform(library("compose-bom"))
    "implementation"(bom)
    "implementation"(library("compose-material3"))
    "implementation"(library("compose-ui"))
    "implementation"(library("compose-ui-tooling-preview"))
    "debugImplementation"(library("compose-ui-tooling"))
    "debugImplementation"(library("compose-ui-test-manifest"))
    "testImplementation"(bom)
    "testImplementation"(library("compose-ui-test-junit4"))
}
