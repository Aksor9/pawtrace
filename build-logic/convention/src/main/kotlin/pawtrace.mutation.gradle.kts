// Mutation tests: they change the code in small ways, and a test has to notice (S14-T10). They take minutes, so they
// are not in `check` but in the workflow of `main`.
plugins {
    id("pawtrace.kotlin.jvm")
}

val mutation = extensions.create<PawTraceMutationExtension>("pawtraceMutation")
val pitest = configurations.create("pitest")
val sets = the<SourceSetContainer>()

dependencies {
    pitest(library("pitest-command-line"))
    pitest(library("pitest-junit"))
    pitest(library("junit-launcher"))
}

val given =
    objects.newInstance<MutationArguments>().apply {
        classes.from(sets["main"].output.classesDirs)
        sources = layout.projectDirectory.dir("src/main/kotlin")
        packages = "${project.conventionalNamespace}.*"
        minScore = mutation.minScore
        excludedTests = mutation.excludedTests
        report = layout.buildDirectory.dir("reports/mutation")
    }

tasks.register<JavaExec>("mutationTest") {
    group = "verification"
    description = "Changes the code in small ways, and fails if the tests do not notice enough of them."
    classpath(pitest, sets["test"].runtimeClasspath)
    mainClass = "org.pitest.mutationtest.commandline.MutationCoverageReport"
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
    argumentProviders.add(given)
}
