import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Signing is driven by a gitignored keystore.properties (docs/build.md#signing). With it,
// debug and release are both signed with the release key (D-041). Absent it (e.g. a fresh
// clone of the public repo), debug uses the SDK debug key and release goes unsigned — the
// project still compiles for anyone.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

// User-visible app name and tagline, defined once in gradle.properties (app.name, app.tagline).
val appName: String = providers.gradleProperty("app.name").get()
val appTagline: String = providers.gradleProperty("app.tagline").get()

android {
    namespace = "app.lector"
    compileSdk = 35

    // AGP embeds a Google Play dependency-reporting blob in the APK signing block by
    // default. F-Droid's `check apk` scanner rejects any extra signing block, and it is
    // Play-oriented metadata a FOSS build has no use for. Off in both outputs.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // PdfBox-Android pulls in BouncyCastle (encrypted PDFs). R8 strips every BouncyCastle class
    // this app doesn't use (all of them, today), but not its data files: ~4 MB of post-quantum
    // tables (pqc/…/sike, picnic) and X.509 messages that nothing can load (D-046).
    packaging {
        resources {
            excludes += "org/bouncycastle/**"
        }
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        // The app's own id (D-038; set while it was named Lector - San), so it installs next to the original Lector.
        // Code namespace stays app.lector. Permanent from v0.7.0: changing it again makes
        // a separate app, and updates from GitHub Releases stop reaching existing installs.
        applicationId = "io.github.sshedbalkar.lectorsan"
        minSdk = 26
        targetSdk = 35
        versionCode = 28
        versionName = "1.1.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        resValue("string", "app_name", appName)
        resValue("string", "app_title", "$appName - $appTagline")
    }

    buildTypes {
        // Debug builds get their own id so they install next to the released app instead of
        // replacing it and its library. Release keeps the id. With keystore.properties present,
        // every local build (debug too) is signed with the release key (D-041); without it,
        // debug falls back to the SDK debug key and release goes unsigned.
        debug {
            applicationIdSuffix = ".debug"
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Required for F-Droid reproducible builds: AGP otherwise embeds
            // META-INF/version-control-info.textproto, whose contents depend on the
            // build environment's git checkout. A build made outside a git tree writes
            // NO_SUPPORTED_VCS_FOUND while F-Droid's writes the commit hash, so the
            // APKs can never match. Omitting the file entirely makes both sides equal.
            vcsInfo { include = false }
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

// FOSS-clean constraint: no Play Services, no Firebase, no billing,
// no analytics — in ANY flavor. Additions here must pass F-Droid inclusion.
dependencies {
    implementation(project(":core"))

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.pdfbox.android) // PDF text extraction (Apache-2.0, FOSS-clean)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
}
