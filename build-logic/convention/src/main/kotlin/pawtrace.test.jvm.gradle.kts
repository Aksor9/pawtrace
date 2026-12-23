plugins {
    id("org.jetbrains.kotlin.jvm")
}

dependencies {
    "testImplementation"(library("coroutines-test"))
    "testImplementation"(library("junit-jupiter"))
    "testImplementation"(library("kotlin-test"))
    "testImplementation"(library("turbine"))
    "testRuntimeOnly"(library("junit-launcher"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
