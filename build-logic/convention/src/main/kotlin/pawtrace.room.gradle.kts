plugins {
    id("com.google.devtools.ksp")
    id("androidx.room3")
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    "implementation"(library("room-runtime"))
    "ksp"(library("room-compiler"))
}
