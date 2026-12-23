plugins {
    id("pawtrace.android.library")
    id("pawtrace.android.compose")
    id("pawtrace.hilt")
}

dependencies {
    "implementation"(project(":core:designsystem"))
    "implementation"(project(":core:domain"))
    "implementation"(library("hilt-viewmodel-compose"))
    "implementation"(library("lifecycle-runtime-compose"))
    "testImplementation"(project(":core:testing"))
}
