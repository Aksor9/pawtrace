import dev.detekt.gradle.Detekt

plugins {
    id("com.diffplug.spotless")
    id("dev.detekt")
    id("org.jetbrains.kotlinx.kover")
}

val quality = extensions.create<PawTraceQualityExtension>("pawtraceQuality")
quality.minCoverage.convention(60)

// ADR-007: no artifact of Google Play Services, direct or transitive, ever reaches a classpath.
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group.startsWith("com.google.android.gms") || requested.group.startsWith("com.google.firebase")) {
            throw GradleException("${requested.group}:${requested.name} needs Google Play Services (ADR-007)")
        }
    }
}

spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint(version("ktlint"))
    }
    kotlinGradle {
        ktlint(version("ktlint"))
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.layout.projectDirectory.file("config/detekt/detekt.yml"))
}

dependencies {
    "detektPlugins"("org.pawtrace.buildlogic:detekt-rules")
}

tasks.withType<Detekt>().configureEach {
    jvmTarget = version("jdk")
}

kover {
    reports {
        filters {
            excludes {
                // What Hilt writes is not code of this project, and its tests are those of Hilt.
                annotatedBy("dagger.internal.DaggerGenerated")
                classes("hilt_aggregated_deps.*", "dagger.hilt.internal.*", "*.Hilt_*", "*Factory\$InstanceHolder")
            }
        }
        verify {
            rule("Minimum line coverage") {
                minBound(quality.minCoverage)
            }
        }
    }
}
