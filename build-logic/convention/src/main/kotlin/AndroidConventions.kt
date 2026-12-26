import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.Lint
import org.gradle.api.JavaVersion
import org.gradle.api.Project

/** The single place where the base package is defined. */
const val BASE_PACKAGE = "org.pawtrace"

/** `:core:map-ui` becomes `org.pawtrace.core.mapui`. */
val Project.conventionalNamespace: String
    get() = BASE_PACKAGE + path.replace(':', '.').replace("-", "")

/** What the application and the libraries share. */
fun Project.configureAndroid(android: CommonExtension) {
    android.namespace = conventionalNamespace
    android.compileSdk {
        version =
            release(this@configureAndroid.version("compileSdk").toInt()) {
                minorApiLevel = this@configureAndroid.version("compileSdkMinor").toInt()
            }
    }
    android.defaultConfig.minSdk = version("minSdk").toInt()
    android.compileOptions.sourceCompatibility = JavaVersion.toVersion(version("jdk"))
    android.compileOptions.targetCompatibility = JavaVersion.toVersion(version("jdk"))
    android.testOptions.unitTests.isIncludeAndroidResources = true
    // Two invented languages for the tests: one with long words and accents, and one from right to left.
    android.buildTypes.getByName("debug").isPseudoLocalesEnabled = true
    configureLint(android.lint)
}

private fun configureLint(lint: Lint) {
    lint.checkDependencies = false
    lint.error +=
        listOf(
            // Text and languages (RF-CFG)
            "HardcodedText",
            "ExtraTranslation",
            "MissingQuantity",
            "StringFormatMatches",
            "StringFormatInvalid",
            // Accessibility
            "ContentDescription",
            "LabelFor",
            "TouchTargetSizeCheck",
            "ClickableViewAccessibility",
            "KeyboardInaccessibleWidget",
        )
    // Renovate proposes updates; a new release must not break an unrelated build.
    lint.disable += listOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    // A language of the community can be half done: `TranslationsTest` looks after those that are published.
    lint.disable += "MissingTranslation"
}
