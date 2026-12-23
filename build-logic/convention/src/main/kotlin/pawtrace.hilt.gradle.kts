plugins {
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

// Hilt bundles a metadata reader older than our Kotlin. Remove when Hilt supports it.
configurations.configureEach {
    resolutionStrategy.force(library("kotlin-metadata"))
}

dependencies {
    "implementation"(library("hilt-android"))
    "ksp"(library("hilt-compiler"))
}
