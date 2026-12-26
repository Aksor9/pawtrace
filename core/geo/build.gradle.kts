plugins {
    id("pawtrace.mutation")
}

pawtraceQuality {
    minCoverage = 80
}

pawtraceMutation {
    minScore = 88
}

dependencies {
    api(project(":core:model"))
}
