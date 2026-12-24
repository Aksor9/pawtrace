import com.android.build.api.dsl.CommonExtension

// Screenshot tests: recordRoborazziDebug writes the reference images and `check` compares with them.
plugins {
    id("io.github.takahirom.roborazzi")
}

roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
}

extensions.configure<CommonExtension>("android") {
    // Shadows and shapes as a phone draws them.
    testOptions.unitTests.all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
}

tasks.named("check") {
    dependsOn("verifyRoborazziDebug")
}

dependencies {
    "testImplementation"(library("roborazzi"))
    "testImplementation"(library("roborazzi-compose"))
}
