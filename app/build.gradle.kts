import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/*
 * Data source — the same switch as the iOS build settings `EKADR_DATA_SOURCE` / `EKADR_API_BASE_URL`:
 *  - debug   → `demo` (on-device demo data, every screen shows a DEMO badge);
 *  - release → `api` with an empty URL until the backend team provides one
 *              ("server not configured" — nothing is faked).
 * Override: `-PekadrDataSource=api -PekadrApiBaseUrl=https://api.ekadr.uz/api/v1/`.
 */
val releaseApiBaseUrl = (project.findProperty("ekadrApiBaseUrl") as String?) ?: ""
val debugDataSource = (project.findProperty("ekadrDataSource") as String?) ?: "demo"
/** Release data source: `api` by default; `-PekadrReleaseDataSource=demo` for a demo build (DEMO badge everywhere). */
val releaseDataSource = (project.findProperty("ekadrReleaseDataSource") as String?) ?: "api"

/*
 * Release signing — read from `keystore.properties` in the project root (git-ignored; never commit it or the
 * keystore). Without that file the release build is unsigned.
 */
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "uz.ekadr.employee"
    compileSdk = 36

    defaultConfig {
        applicationId = "uz.ekadr.employee"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "EK_DATA_SOURCE", "\"$debugDataSource\"")
            buildConfigField("String", "EK_API_BASE_URL", "\"$releaseApiBaseUrl\"")
        }
        release {
            buildConfigField("String", "EK_DATA_SOURCE", "\"$releaseDataSource\"")
            buildConfigField("String", "EK_API_BASE_URL", "\"$releaseApiBaseUrl\"")
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-opt-in=kotlinx.serialization.ExperimentalSerializationApi")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.okhttp)
    implementation(libs.androidx.biometric)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.face)
    implementation(libs.play.location)
    implementation(libs.androidx.exifinterface)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
