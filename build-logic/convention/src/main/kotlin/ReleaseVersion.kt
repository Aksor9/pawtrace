import org.gradle.api.Project
import java.util.Properties

/** @param code the number that Android compares (SDD §17.3). */
class ReleaseVersion(
    val name: String,
    val code: Int,
)

/** That of `version.properties`, which has both numbers because F-Droid can not compute them. */
fun Project.releaseVersion(): ReleaseVersion {
    val file = layout.projectDirectory.file("version.properties")
    val values =
        Properties().apply {
            load(
                providers
                    .fileContents(file)
                    .asText
                    .get()
                    .reader(),
            )
        }
    val name = values.getProperty("name")
    val parts = name.split('.').map(String::toInt)
    check(parts.size == 3 && parts.drop(1).all { it < 100 }) { "$name is not MAJOR.MINOR.PATCH, or is too big" }
    val code = parts[0] * 10_000 + parts[1] * 100 + parts[2]
    check(values.getProperty("code") == "$code") { "The code of $name is $code" }
    return ReleaseVersion(name, code)
}
