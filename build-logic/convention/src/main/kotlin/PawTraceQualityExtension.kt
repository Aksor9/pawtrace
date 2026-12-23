import org.gradle.api.provider.Property

/** Per-module quality settings, exposed as `pawtraceQuality { }`. */
interface PawTraceQualityExtension {
    /** Minimum line coverage in percent (SDD §16.5): 80 for domain, protocol and geodesy; 60 elsewhere. */
    val minCoverage: Property<Int>
}
