import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

/**
 * Screen renders (app/src/test/.../screenshots, docs/design/discovery/rendering.md, tools/render.sh):
 * `-Pscreenshots` renders PNGs, `-Pscreenshots=verify` compares with the ones already there. Without
 * it those classes are left out and the unit tests run as they always did.
 */
val screenshots: String? = providers.gradleProperty("screenshots").orNull?.lowercase()?.ifEmpty { "record" }
    ?.let { if (it == "true") "record" else it }
    ?.also { require(it in setOf("record", "verify", "compare")) { "-Pscreenshots is record, verify or compare, not $it" } }

/** local.properties (never committed): machine paths and keys. */
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}

/** A value from local.properties, else from the environment, else null. */
fun localValue(key: String, env: String): String? =
    (localProps.getProperty(key) ?: System.getenv(env))?.trim()?.takeIf { it.isNotEmpty() }

/**
 * Upload signing for the play flavor. keystore.properties lives OUTSIDE this public repo; its path
 * comes from local.properties (`play.keystoreProperties`) or PLAY_KEYSTORE_PROPERTIES. Without it
 * the play release still builds, unsigned. See RELEASE.md.
 */
val uploadKeystore: Properties? = localValue("play.keystoreProperties", "PLAY_KEYSTORE_PROPERTIES")
    ?.let { file(it) }
    ?.also { require(it.isFile) { "play.keystoreProperties points at a missing file: $it" } }
    ?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

/** Map tiles of the play flavor (https://client.stadiamaps.com). Without it the map stays empty. */
val stadiaKey: String? = localValue("stadia.apiKey", "STADIA_API_KEY")
    ?.also { require(it.all { c -> c.isLetterOrDigit() || c == '-' }) { "stadia.apiKey has unexpected characters" } }
if (stadiaKey == null) {
    gradle.taskGraph.whenReady {
        if (hasTask(":app:bundlePlayRelease")) logger.warn("w: no stadia.apiKey in local.properties: this bundle has no map. Do not upload it.")
    }
}

// versionCode = major * 1,000,000 + minor * 10,000 + patch * 100 + build. Every Play upload uses up
// a code, on every track: raise APP_BUILD (0-99) for each upload of the same APP_VERSION.
val appVersion = providers.gradleProperty("APP_VERSION").get()
val appBuild = providers.gradleProperty("APP_BUILD").get().toInt()
val appVersionCode = appVersion.split(".").map { it.toInt() }.let { (major, minor, patch) ->
    require(minor in 0..99 && patch in 0..99 && appBuild in 0..99) { "minor, patch and APP_BUILD must be 0-99" }
    major * 1_000_000 + minor * 10_000 + patch * 100 + appBuild
}

android {
    namespace = "com.sentinelr8"
    compileSdk = 36

    defaultConfig {
        minSdk = 29
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        uploadKeystore?.let { ks ->
            create("upload") {
                storeFile = file(ks.getProperty("storeFile"))
                storePassword = ks.getProperty("storePassword")
                keyAlias = ks.getProperty("keyAlias")
                keyPassword = ks.getProperty("keyPassword")
            }
        }
    }

    // Everything that differs between the editions is declared here and read through Edition.kt.
    flavorDimensions += "edition"
    productFlavors {
        fun com.android.build.api.dsl.ApplicationProductFlavor.edition(
            name: String, shortName: String, playEdition: Boolean
        ) {
            resValue("string", "app_name", name)
            resValue("string", "scan_tile_label", "$shortName scan")
            buildConfigField("String", "APP_NAME", "\"$name\"")
            buildConfigField("String", "APP_SHORT_NAME", "\"$shortName\"")
            buildConfigField("boolean", "PLAY_EDITION", playEdition.toString())
            // Development recorder for the echo-ranging test (engine/diagnostics/DriveProbe.kt).
            // Off unless the build is made with -PdriveProbe=true, and never in the Play edition.
            val driveProbe = !playEdition && providers.gradleProperty("driveProbe").orNull == "true"
            buildConfigField("boolean", "DRIVE_PROBE", driveProbe.toString())
            // docs/privacy-policy.md, published by GitHub Pages from docs/.
            val policyUrl = if (playEdition) "https://perrytheplaty43.github.io/sentinel-r8/privacy-policy.html" else ""
            buildConfigField("String", "PRIVACY_POLICY_URL", "\"$policyUrl\"")
            buildConfigField("String", "STADIA_API_KEY", "\"${stadiaKey.takeIf { playEdition }.orEmpty()}\"")
            val plugin = if (playEdition) "" else "app.sabre.wzsabre"
            buildConfigField("String", "PREFERRED_CROWD_PLUGIN", "\"$plugin\"")
        }
        // The developer's own build: the id, name and behaviour installed on the phone today.
        create("lab") {
            dimension = "edition"
            applicationId = "com.sentinelr8"
            edition("Sentinel R8", "Sentinel", playEdition = false)
        }
        // Google Play. The id is permanent once the first bundle is uploaded.
        create("play") {
            dimension = "edition"
            applicationId = "com.harkway.app"
            edition("Harkway", "Harkway", playEdition = true)
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    buildTypes {
        release {
            // R8 shrinking: material-icons-extended alone is thousands of classes, nearly all unused.
            // App code is kept whole (proguard-rules.pro); libraries ship their own consumer rules.
            // Signing comes from the flavor: play uses the upload key when one is configured.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Robolectric (screen renders only) reads the app's resources and manifest.
        unitTests.isIncludeAndroidResources = screenshots != null
        unitTests.all { test ->
            if (screenshots == null) {
                test.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 4).coerceIn(1, 4)
                test.exclude("**/screenshots/**")
            } else {
                val flavor = if (test.name.contains("Play")) "play" else "lab"
                test.maxParallelForks = providers.gradleProperty("renderForks").orNull?.toInt() ?: 2
                test.maxHeapSize = "2g"
                test.include("**/screenshots/**")
                test.systemProperty("roborazzi.test.$screenshots", "true")
                test.systemProperty("robolectric.graphicsMode", "NATIVE")
                test.systemProperty("render.dir", layout.buildDirectory.dir("outputs/roborazzi/$flavor").get().asFile.path)
                listOf("shots", "matrix", "frames").forEach { key ->
                    providers.gradleProperty(key).orNull?.let { test.systemProperty("render.$key", it) }
                }
                // The PNGs are the point: never skip a render because nothing changed.
                test.outputs.upToDateWhen { false }
                test.outputs.cacheIf { false }
            }
        }
    }

    sourceSets {
        // Exported Room schemas are read by the JVM migration test.
        getByName("test").resources.srcDir("$projectDir/schemas")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    // CarConnection only (is Android Auto projecting?); Sentinel is not an Android Auto app.
    implementation("androidx.car.app:app:1.4.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Room
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // Coroutines, Serialization, OSMDroid
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    // Unit testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    // Real SQLite for the Room migration test (Room's own compiler already pulls this version).
    testImplementation("org.xerial:sqlite-jdbc:3.41.2.2")

    // Screen renders on the JVM (-Pscreenshots). Test classpath only: nothing here reaches the app.
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.60.0")
}
