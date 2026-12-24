import io.github.takahirom.roborazzi.RoborazziPlugin
import java.util.Properties
import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.roborazzi)
}

abstract class StageReleaseNotes : DefaultTask() {
    @get:InputFile
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val notes: RegularFileProperty

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @TaskAction
    fun stage() {
        val target = assets.file("release-notes.json").get().asFile
        val source = notes.orNull?.asFile
        if (source == null) {
            target.delete()
        } else {
            source.copyTo(target, overwrite = true)
        }
    }
}

val stageReleaseNotes = tasks.register<StageReleaseNotes>("stageReleaseNotes") {
    notes.set(layout.file(providers.gradleProperty("releaseNotesFile").map { rootProject.file(it) }))
    assets.set(layout.buildDirectory.dir("generated/assets/releaseNotes"))
}

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(stageReleaseNotes, StageReleaseNotes::assets)
}

// Debug-only dependencies such as ui-tooling can lift Compose above the BOM for debug and the unit tests
// alone. Code then passes every test and golden but breaks, or renders differently, in the release.
tasks.register("checkComposeVersions") {
    group = "verification"
    description = "Checks that release resolves the same Compose versions as debug and the unit tests."
    val shipped = configurations.named("releaseRuntimeClasspath")
    val others = listOf(
        "releaseCompileClasspath",
        "debugCompileClasspath",
        "debugRuntimeClasspath",
        "debugUnitTestCompileClasspath",
        "debugUnitTestRuntimeClasspath",
    ).map { configurations.named(it) }
    doLast {
        fun composeVersions(classpath: Configuration) = classpath.incoming.resolutionResult.allComponents
            .mapNotNull { it.id as? ModuleComponentIdentifier }
            .filter { it.group.startsWith("androidx.compose") }
            .associate { "${it.group}:${it.module}" to it.version }

        val release = composeVersions(shipped.get())
        check(release.isNotEmpty()) { "The release classpath resolves no Compose modules." }
        val differences = others.flatMap { composeVersions(it.get()).entries }
            .filter { (module, version) -> module in release && version != release[module] }
            .map { (module, version) -> "  $module: release ${release[module]}, elsewhere $version" }
            .distinct().sorted()
        check(differences.isEmpty()) {
            "Release resolves different Compose versions than debug or the unit tests. Raise composeBom in " +
                "gradle/libs.versions.toml to the higher version:\n" + differences.joinToString("\n")
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Read Steam credentials from local.properties (git-ignored). Falls back to empty
// strings so the project always builds; the app surfaces a "Steam not configured"
// state at runtime when either value is blank.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val steamApiKey: String = localProperties.getProperty("steam.apiKey", "").trim()
val steamId: String = localProperties.getProperty("steam.steamId", "").trim()
val jevApiKey: String = localProperties.getProperty("jevapikey", "").trim()

val buildVersionName: String = providers.gradleProperty("versionName").orNull ?: "0.0.0-dev"
val suppliedVersionCode: String? = providers.gradleProperty("versionCode").orNull
val buildVersionCode: Int = suppliedVersionCode?.toIntOrNull()
    ?: if (suppliedVersionCode == null) {
        1
    } else {
        error("versionCode must be an integer, but was '$suppliedVersionCode'")
    }

// Release signing: env vars take precedence (CI), falling back to local.properties
// (git-ignored) for local release builds. Left unconfigured, `release` builds stay
// unsigned and will fail to install on-device — see keystore/README.md.
val releaseStoreFile: String = (System.getenv("RELEASE_KEYSTORE_PATH")
    ?: localProperties.getProperty("release.storeFile", "")).trim()
val releaseStorePassword: String = (System.getenv("RELEASE_KEYSTORE_PASSWORD")
    ?: localProperties.getProperty("release.storePassword", "")).trim()
val releaseKeyAlias: String = (System.getenv("RELEASE_KEY_ALIAS")
    ?: localProperties.getProperty("release.keyAlias", "")).trim()
val releaseKeyPassword: String = (System.getenv("RELEASE_KEY_PASSWORD")
    ?: localProperties.getProperty("release.keyPassword", "")).trim()
val hasReleaseSigningConfig = releaseStoreFile.isNotBlank() &&
    releaseStorePassword.isNotBlank() &&
    releaseKeyAlias.isNotBlank() &&
    releaseKeyPassword.isNotBlank()

android {
    namespace = "com.example.backlogium"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.backlogium"
        minSdk = 33
        targetSdk = 36
        versionCode = buildVersionCode
        versionName = buildVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    }

    signingConfigs {
        if (hasReleaseSigningConfig) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // Distinct installed identity so debug installs side by side with the signed
            // release app (separate data, permissions, notifications, and WorkManager
            // state). The code namespace stays `com.example.backlogium`.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            buildConfigField("String", "STEAM_API_KEY", "\"$steamApiKey\"")
            buildConfigField("String", "STEAM_ID", "\"$steamId\"")
            // Only fills in the key field on the Game tags page. Connecting still takes a tap.
            buildConfigField("String", "JEV_API_KEY", "\"$jevApiKey\"")
        }
        release {
            buildConfigField("String", "STEAM_API_KEY", "\"\"")
            buildConfigField("String", "STEAM_ID", "\"\"")
            buildConfigField("String", "JEV_API_KEY", "\"\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets {
        getByName("androidTest") {
            assets.srcDir("$projectDir/schemas")
        }
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            all {
                it.systemProperties["screenshotSpikeMutation"] =
                    providers.gradleProperty("screenshotSpikeMutation").orElse("false").get()
            }
        }
    }
    lint {
        baseline = file("lint.baseline")
    }
}

@OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/test/snapshots"))
    compare {
        outputDir.set(layout.buildDirectory.dir("outputs/roborazzi/compare"))
    }
}

// The Roborazzi tasks run testDebugUnitTest. On their own they need only the ScreenshotTest category, which
// is what decides which baselines CI verifies. If the unit tests were requested too, the whole suite runs.
gradle.taskGraph.whenReady {
    val unitTestsRequested = hasTask("${project.path}:test") ||
        gradle.startParameter.taskNames.any { it.substringAfterLast(':') == "testDebugUnitTest" }
    if (!unitTestsRequested && allTasks.any { it is RoborazziPlugin.RoborazziTask }) {
        tasks.withType<Test>().configureEach {
            useJUnit { includeCategories("com.example.backlogium.ui.screenshot.ScreenshotTest") }
        }
    }
}

dependencies {
    implementation(project(":gamification"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // ProcessLifecycleOwner — the app-foreground presence re-check (fix-live-status-detection)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // WorkManager
    implementation(libs.androidx.work.runtime.ktx)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Image loading
    implementation(libs.coil.compose)

    // Visual identity (restyle-visual-identity)
    implementation(libs.lottie.compose)
    implementation(libs.compose.icons.tabler)

    // Freeform logging facade (add-sync-diagnostics)
    implementation(libs.timber)

    // Tests
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.androidx.ui.test.manifest)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    // Gap-plan navigation coverage: both entry points must resolve to one route.
    androidTestImplementation(libs.androidx.navigation.testing)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

// The Robolectric suite runs thousands of tests in one Windows worker by default.
// Periodically recycle it to bound accumulated test state, open handles, and heap use.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    maxHeapSize = "1g"
    forkEvery = 100
}
