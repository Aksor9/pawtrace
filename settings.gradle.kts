pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "pawtrace"

// Also as a regular build, so that its detekt rules can be used as a dependency.
includeBuild("build-logic")

include(
    ":app",
    ":architecture-tests",
    ":benchmark",
    ":core:common",
    ":core:database",
    ":core:datastore",
    ":core:designsystem",
    ":core:domain",
    ":core:geo",
    ":core:location",
    ":core:map-ui",
    ":core:maps",
    ":core:mesh",
    ":core:mesh-simulator",
    ":core:model",
    ":core:notifications",
    ":core:testing",
    ":e2e",
    ":feature:alerts",
    ":feature:diagnostics",
    ":feature:gateways",
    ":feature:map",
    ":feature:navigate",
    ":feature:offlinemaps",
    ":feature:onboarding",
    ":feature:outings",
    ":feature:provisioning",
    ":feature:settings",
    ":feature:share",
    ":feature:subjects",
)
