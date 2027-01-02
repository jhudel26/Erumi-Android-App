import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.kapt)
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun secretProperty(name: String, vararg envNames: String): String? =
    (project.findProperty(name) as String?)?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: envNames.firstNotNullOfOrNull { System.getenv(it)?.takeIf { v -> v.isNotBlank() } }

android {
    namespace = "com.erumi.nativeapp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.erumi.nativeapp"
        minSdk = 26
        targetSdk = 34
        versionCode = 18
        versionName = "2.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // Centralized Cloudflare R2 updater configuration (override via keystore.properties, -P flags, or CI)
        // Set UPDATE_PUBLIC_KEY (Base64 X.509 ECDSA P-256 public key or PEM) ONLY once update.json on R2 includes a matching "signature".
        val updateManifestUrl = (secretProperty("UPDATE_MANIFEST_URL", "UPDATE_MANIFEST_URL")
            ?: "https://pub-ea7a053f2308483e90a9d1c4efdcc55c.r2.dev/android/update.json")
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\r", "")
            .replace("\n", "")
        val updatePublicKey = secretProperty("UPDATE_PUBLIC_KEY", "UPDATE_PUBLIC_KEY")
            .orEmpty()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\r", "")
            .replace("\n", "\\n")
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$updateManifestUrl\"")
        buildConfigField("String", "UPDATE_PUBLIC_KEY", "\"$updatePublicKey\"")
    }

    signingConfigs {
        create("Erumi") {
            val envStoreFile = secretProperty("RELEASE_STORE_FILE", "RELEASE_STORE_FILE")
            val candidateStore = when {
                !envStoreFile.isNullOrBlank() -> rootProject.file(envStoreFile)
                rootProject.file("release-keystore.jks").exists() -> rootProject.file("release-keystore.jks")
                else -> rootProject.file("key")
            }
            val envStorePassword = secretProperty("RELEASE_STORE_PASSWORD", "RELEASE_STORE_PASSWORD", "KEYSTORE_PASSWORD")
            val envKeyAlias = secretProperty("RELEASE_KEY_ALIAS", "RELEASE_KEY_ALIAS", "KEY_ALIAS")
            val envKeyPassword = secretProperty("RELEASE_KEY_PASSWORD", "RELEASE_KEY_PASSWORD", "KEY_PASSWORD")

            if (candidateStore.exists() && !envStorePassword.isNullOrBlank() &&
                !envKeyAlias.isNullOrBlank() && !envKeyPassword.isNullOrBlank()
            ) {
                storeFile = candidateStore
                storePassword = envStorePassword
                keyAlias = envKeyAlias
                keyPassword = envKeyPassword
            }
        }
    }

    buildTypes {
        release {
            val erumiSigning = signingConfigs.getByName("Erumi")
            if (erumiSigning.storeFile != null) {
                signingConfig = erumiSigning
            } else {
                val isBuildingRelease = gradle.startParameter.taskNames.any {
                    it.contains("Release", ignoreCase = true) &&
                        !it.contains("lint", ignoreCase = true)
                }
                if (isBuildingRelease) {
                    throw GradleException(
                        "Release signing credentials are missing. Provide keystore.properties or RELEASE_STORE_FILE/KEYSTORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD env vars."
                    )
                }
            }
            isMinifyEnabled = true
            // Note: isShrinkResources enabled - ensure all resources are properly referenced
            // Resources in res/drawable, res/values, res/mipmap are used at runtime
            // Test release build thoroughly before pushing to production
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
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
    }

    composeOptions {
        kotlinCompilerExtensionVersion = libs.versions.composeCompiler.get()
    }

    kapt {
        arguments {
            arg("room.schemaLocation", "$projectDir/schemas")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    // Required to align transitive Fragment version (>=1.3.0) with androidx.activity:1.8.2 registerForActivityResult
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Networking & Serialization
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.gson)
    implementation(libs.jsoup)

    // Image Loading
    implementation(libs.coil.compose)

    // Video Playback & Downloads
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.database)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)

    // Local Storage (Room DB & DataStore)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    kapt(libs.room.compiler)
    implementation(libs.datastore.preferences)

    // Background Execution (WorkManager)
    implementation(libs.androidx.work.runtime.ktx)

    // Coroutines
    implementation(libs.coroutines.android)

    // QR Code Scanner (Google Play Services — no camera permission required)
    implementation(libs.play.services.code.scanner)

    // Unit Testing
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
