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
        into(layout.buildDirectory.dir("generated/schemas"))
    }

tasks.processResources {
    from(copySchemas) { into("schemas") }
}

val buildFixturePackages =
    tasks.register<Exec>("buildFixturePackages") {
        workingDir = repositoryRoot.asFile
        commandLine("node", "fixtures/packages/build.ts")
    }

dependencies {
    implementation(libs.jsonschema.validator)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.tink.android)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    dependsOn(buildFixturePackages)
    systemProperty("kipkit.fixtures.packages", repositoryRoot.dir("fixtures/packages").asFile.absolutePath)
    inputs.dir(repositoryRoot.dir("fixtures/packages")).withPropertyName("fixturesPackages")
}
