plugins {
    id("org.jetbrains.kotlin.jvm")
    id("pawtrace.quality")
    id("pawtrace.test.jvm")
}

kotlin {
    jvmToolchain(version("jdk").toInt())
    explicitApi()
    compilerOptions {
        allWarningsAsErrors = true
    }
}
