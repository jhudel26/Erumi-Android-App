plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.kapt)
}

android {
    namespace = "com.erumi.nativeapp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.erumi.nativeapp"
        minSdk = 26
        targetSdk = 34
        versionCode = 14
        versionName = "2.0.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // Centralized Cloudflare R2 updater configuration (override via gradle.properties or CI)
        // SECURITY WARNING: Set UPDATE_PUBLIC_KEY in gradle.properties for APK signature verification
        // The public key should contain the PEM-formatted ECDSA public key for validating update signatures
        val updateManifestUrl = (project.findProperty("UPDATE_MANIFEST_URL") as String?)
            ?: "https://pub-ea7a053f2308483e90a9d1c4efdcc55c.r2.dev/android/update.json"
        val updatePublicKey = (project.findProperty("UPDATE_PUBLIC_KEY") as String?)
            ?: "" // Empty = signature verification disabled (INSECURE for production)
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$updateManifestUrl\"")
        buildConfigField("String", "UPDATE_PUBLIC_KEY", "\"$updatePublicKey\"")
    }

    signingConfigs {
        create("Erumi") {
            // Note: In production, use gradle.properties or environment variables:
            // storePassword = project.findProperty("RELEASE_STORE_PASSWORD") as String? ?: System.getenv("RELEASE_STORE_PASSWORD")
            // keyAlias = project.findProperty("RELEASE_KEY_ALIAS") as String? ?: "erumiapp"
            // keyPassword = project.findProperty("RELEASE_KEY_PASSWORD") as String? ?: System.getenv("RELEASE_KEY_PASSWORD")

            keyAlias = "erumiapp"
            storeFile = rootProject.file("key")
            storePassword = "152526"
            keyPassword = "152526"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("Erumi")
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
        kotlinCompilerExtensionVersion = "1.5.10"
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
    implementation(libs.error.prone.annotations)
    implementation(libs.gson)
    implementation(libs.jsoup)

    // Image Loading
    implementation(libs.coil.compose)

    // Video Playback & Downloads
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.database)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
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

    // Unit Testing
    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
