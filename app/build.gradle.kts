import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services) apply false
    id("com.chaquo.python")
}

// Firebase configuration is supplied by the developer; offline Python builds do not require secrets.
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

chaquopy { defaultConfig { version = "3.11" } }

android {
    namespace = "app.eddy.browser"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.aistudio.starkbiogen.kxmprq"
        minSdk = 29
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        targetSdk = 37
        versionCode = 51
        versionName = "0.7.0-agent-alpha"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val envProps = Properties().apply {
            rootProject.file(".env").takeIf { it.exists() }?.inputStream()?.use(::load)
        }
        val appCheckDebugToken = envProps.getProperty("FIREBASE_APPCHECK_DEBUG_TOKEN")
            ?: System.getenv("FIREBASE_APPCHECK_DEBUG_TOKEN")
            ?: ""
        // Do not embed provider keys in APKs. Configure encrypted runtime connections.
        val starkApiKey = ""
        val starkBackendUrl = envProps.getProperty("STARK_BACKEND_URL")
            ?: System.getenv("STARK_BACKEND_URL")
            ?: "http://10.0.2.2:8000"
        buildConfigField("String", "FIREBASE_APPCHECK_DEBUG_TOKEN", "\"$appCheckDebugToken\"")
        buildConfigField("String", "STARK_API_KEY", "\"$starkApiKey\"")
        buildConfigField("String", "STARK_BACKEND_URL", "\"$starkBackendUrl\"")
    }

    // Release signing reads keystore.properties (git-ignored). Without it, e.g. on CI, the release APK stays unsigned.
    val keystoreProps = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
    }
    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (keystoreProps.isNotEmpty()) {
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
            if (rootProject.file("debug.keystore").exists()) signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // F-Droid rejects the encrypted Google dependency blob AGP adds to the APK signing block.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // Lists the values-xx folders in the manifest, so Android 13+ offers them in the per-app language setting.
    androidResources { generateLocaleConfig = true }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    // Resolve a modern Fragment version for Activity Result compatibility (Android lint).
    implementation("androidx.fragment:fragment:1.8.9")
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.commons.math3)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.android.gms:play-services-auth:21.4.0")
    implementation(libs.firebase.appcheck.recaptcha)
    implementation(libs.firebase.appcheck.debug)
    testImplementation(libs.junit)
    testImplementation("org.json:json:20250517")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation(libs.junit)
}
