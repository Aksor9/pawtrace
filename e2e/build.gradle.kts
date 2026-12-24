plugins {
    id("pawtrace.android.endtoend")
}

android {
    targetProjectPath = ":app"
    // What a real node said, without its keys.
    sourceSets
        .getByName("main")
        .assets.directories
        .add("../core/mesh/src/test/resources/fixtures")
}
