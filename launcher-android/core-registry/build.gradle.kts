plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    explicitApi()
    jvmToolchain(17)
}

val repositoryRoot: Directory = rootProject.layout.projectDirectory.dir("..")

val copySchemas =
    tasks.register<Copy>("copySchemas") {
        from(repositoryRoot.dir("docs/schemas")) { include("*.json") }
        into(layout.buildDirectory.dir("generated/registry-schemas"))
    }

tasks.processResources {
    from(copySchemas) { into("registry-schemas") }
}

val buildFixtureRegistry =
    tasks.register<Exec>("buildFixtureRegistry") {
        workingDir = repositoryRoot.asFile
        commandLine("node", "fixtures/registry/build.ts")
    }

dependencies {
    api(project(":core-package"))
    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)
    implementation(libs.jsonschema.validator)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.okhttp.mockwebserver)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    dependsOn(buildFixtureRegistry)
    systemProperty("kipkit.fixtures.registry", repositoryRoot.dir("fixtures/registry").asFile.absolutePath)
    inputs.dir(repositoryRoot.dir("fixtures/registry")).withPropertyName("fixturesRegistry")
}
