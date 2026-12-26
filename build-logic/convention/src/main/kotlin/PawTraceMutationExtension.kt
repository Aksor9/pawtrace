import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property

interface PawTraceMutationExtension {
    /** The smallest part of the changes that the tests have to notice, in percent. */
    val minScore: Property<Int>

    /** Those too slow to repeat for each change. They still run in `check`. */
    val excludedTests: ListProperty<String>
}
