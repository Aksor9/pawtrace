plugins {
    id("pawtrace.kotlin.jvm")
}

dependencies {
    api(project(":core:domain"))
    api(libs.coroutines.test)
    api(libs.kotlin.test)
}
