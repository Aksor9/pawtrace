plugins {
    base
    id("com.diffplug.spotless")
}

spotless {
    kotlinGradle {
        target("*.gradle.kts", "build-logic/*.gradle.kts", "build-logic/*/*.gradle.kts")
        ktlint(version("ktlint"))
    }
    kotlin {
        target("build-logic/*/src/**/*.kt")
        ktlint(version("ktlint"))
    }
}

tasks.named("check") {
    dependsOn(gradle.includedBuild("build-logic").task(":detekt-rules:test"))
}
