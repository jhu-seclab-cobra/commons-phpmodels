dependencies {
    api(libs.cobra.commons.value)
    implementation(libs.jackson.dataformat.yaml)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.snakeyaml)
    testImplementation(libs.junit.jupiter)
}

// `DesignLinkTest` reads the pages, so a change of pages alone reruns the task.
tasks.test {
    inputs.dir("../docs").withPropertyName("designPages").withPathSensitivity(PathSensitivity.RELATIVE)
}
