import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Licensed NDI SDK (gitignored). Without it the native bridge is skipped and the
// app reports "SDK NDI indisponible" in the NDI monitor.
val ndiSdkDir = rootProject.file("third_party/ndi/NDI SDK for Android")
val hasNdiSdk = ndiSdkDir.resolve("include/Processing.NDI.Lib.h").exists() &&
    listOf("arm64-v8a", "armeabi-v7a").all { ndiSdkDir.resolve("lib/$it/libndi.so").exists() }

// Release key: described by keystore.properties (gitignored, with the keystore itself kept
// outside the repository). Without it, release builds are left unsigned.
val releaseKey = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.reader().use { load(it) } }
}

android {
    namespace = "com.mareg74.osccontroller"
    compileSdk = 34
    ndkVersion = "26.1.10909125"
    defaultConfig {
        applicationId = "com.mareg74.osccontroller"
        minSdk = 26
        targetSdk = 34
        versionCode = 13
        versionName = "1.0.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        if (hasNdiSdk) {
            externalNativeBuild {
                cmake {
                    cppFlags += "-std=c++17"
                    arguments += listOf("-DANDROID_STL=c++_shared")
                    // AYN Thor is arm64; keep armeabi-v7a for broader devices.
                    abiFilters += listOf("arm64-v8a", "armeabi-v7a")
                }
            }
        }
    }
    if (hasNdiSdk) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    }
    sourceSets {
        getByName("main") {
            // Package prebuilt libndi.so from the local licensed SDK (gitignored).
            jniLibs.srcDir(
                ndiSdkDir.resolve("lib"),
            )
        }
    }
    signingConfigs {
        releaseKey?.let { key ->
            create("release") {
                storeFile = file(key.getProperty("storeFile"))
                storePassword = key.getProperty("storePassword")
                keyAlias = key.getProperty("keyAlias")
                keyPassword = key.getProperty("storePassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // SDK folder ships emulator ABIs; Thor build only needs ARM.
        jniLibs.excludes += listOf("**/x86/**", "**/x86_64/**")
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
