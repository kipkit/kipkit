import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val repositoryRoot: Directory = rootProject.layout.projectDirectory.dir("..")

val launcherVersion =
    Properties().apply {
        layout.projectDirectory
            .file("version.properties")
            .asFile
            .inputStream()
            .use(::load)
    }

// Release repository for launcher self-updates (docs/specs/launcher-android.md#launcher-updates). Empty = updater off.
val updateRepo: String = providers.gradleProperty("kipkit.updateRepo").getOrElse("")

// Registry that release builds use as the default one until the user saves another (docs/specs/launcher-android.md). Empty = none.
val defaultRegistry: String = providers.gradleProperty("kipkit.defaultRegistry").getOrElse("")

// Release key, outside the repository; `pnpm android-release` passes these from the OS keychain.
val releaseKeystore: String? = providers.environmentVariable("KIPKIT_RELEASE_KEYSTORE").orNull
val releaseKeystorePassword: String? = providers.environmentVariable("KIPKIT_RELEASE_KEYSTORE_PASSWORD").orNull

android {
    namespace = "dev.kipkit.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.kipkit.launcher"
        minSdk = 26
        targetSdk = 36
        versionCode = launcherVersion.getProperty("versionCode").toInt()
        versionName = launcherVersion.getProperty("versionName")
        buildConfigField("String", "UPDATE_REPO", "\"\"")
        buildConfigField("String", "DEFAULT_REGISTRY", "\"\"")
    }

    signingConfigs {
        if (releaseKeystore != null && releaseKeystorePassword != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storeType = "pkcs12"
                storePassword = releaseKeystorePassword
                keyAlias = "kipkit"
                keyPassword = releaseKeystorePassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            // R8: shrink, optimise and obfuscate. Libraries ship their own keep rules; ours are in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
            buildConfigField("String", "DEFAULT_REGISTRY", "\"$defaultRegistry\"")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // A sentence missing in a language would show in English there: never ship that (docs/specs/launcher-android.md#languages).
        error += setOf("MissingTranslation", "ExtraTranslation")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core-package"))
    implementation(project(":core-registry"))
    implementation(project(":runtime"))
    implementation(project(":scheduler"))
    implementation(project(":storage"))
    implementation(libs.androidx.work.runtime)
    implementation(libs.quickjs.kt)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)
    implementation(libs.tink.android)
    implementation(libs.zxing.core)
    implementation(libs.zxing.embedded)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(platform(libs.okhttp.bom))
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // One fixture task for every module: two copies running in parallel overwrite each other's files.
    dependsOn(":core-registry:buildFixtureRegistry")
    systemProperty("kipkit.fixtures.registry", repositoryRoot.dir("fixtures/registry").asFile.absolutePath)
    systemProperty("kipkit.fixtures.packages", repositoryRoot.dir("fixtures/packages").asFile.absolutePath)
    inputs.dir(repositoryRoot.dir("fixtures/registry")).withPropertyName("fixturesRegistry")
    inputs.dir(repositoryRoot.dir("fixtures/packages")).withPropertyName("fixturesPackages")
}
