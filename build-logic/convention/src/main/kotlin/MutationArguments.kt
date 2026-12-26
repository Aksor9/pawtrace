import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.process.CommandLineArgumentProvider

/** What Pitest gets on its command line. */
abstract class MutationArguments : CommandLineArgumentProvider {
    /** Where the code to change is: without it, Pitest changes the tests too. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val classes: ConfigurableFileCollection

    @get:Internal
    abstract val sources: DirectoryProperty

    @get:Input
    abstract val packages: Property<String>

    @get:Input
    abstract val minScore: Property<Int>

    @get:Input
    abstract val excludedTests: ListProperty<String>

    @get:OutputDirectory
    abstract val report: DirectoryProperty

    override fun asArguments(): Iterable<String> =
        listOf(
            "--mutableCodePaths=${classes.files.joinToString(",")}",
            "--targetClasses=${packages.get()}",
            "--targetTests=${packages.get()}",
            "--sourceDirs=${sources.get().asFile}",
            "--reportDir=${report.get().asFile}",
            "--outputFormats=HTML,XML",
            "--timestampedReports=false",
            "--threads=${Runtime.getRuntime().availableProcessors()}",
            "--jvmArgs=-Xmx768m",
            // What the compiler writes, and not a person.
            "--excludedClasses=*\$\$serializer",
            "--excludedMethods=component*,copy*,hashCode,toString",
            "--avoidCallsTo=kotlin.jvm.internal,kotlin.ResultKt,kotlinx.coroutines",
            "--excludedTestClasses=${excludedTests.get().joinToString(",")}",
            "--mutationThreshold=${minScore.get()}",
        )
}
