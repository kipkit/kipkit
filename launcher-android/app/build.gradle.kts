plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val repositoryRoot: Directory = rootProject.layout.projectDirectory.dir("..")

android {
    namespace = "dev.kipkit.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.kipkit.launcher"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

val buildFixtureRegistry =
    tasks.register<Exec>("buildFixtureRegistry") {
        workingDir = repositoryRoot.asFile
        commandLine("node", "fixtures/registry/build.ts")
    }

dependencies {
    implementation(project(":core-package"))
    implementation(project(":core-registry"))
    implementation(project(":runtime"))
    implementation(project(":storage"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.tink.android)
    implementation(libs.zxing.core)
    implementation(libs.zxing.embedded)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(platform(libs.okhttp.bom))
    testImplementation(libs.okhttp.mockwebserver)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    dependsOn(buildFixtureRegistry)
    systemProperty("kipkit.fixtures.registry", repositoryRoot.dir("fixtures/registry").asFile.absolutePath)
    systemProperty("kipkit.fixtures.packages", repositoryRoot.dir("fixtures/packages").asFile.absolutePath)
    inputs.dir(repositoryRoot.dir("fixtures/registry")).withPropertyName("fixturesRegistry")
    inputs.dir(repositoryRoot.dir("fixtures/packages")).withPropertyName("fixturesPackages")
}
