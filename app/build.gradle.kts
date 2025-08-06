plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose") // <— NEW
}

android {
    namespace    = "com.smartherd.instaapp_mlkit_unb"
    compileSdk   = 36

    defaultConfig {
        applicationId        = "com.smartherd.instaapp_mlkit_unb"
        minSdk               = 26
        targetSdk            = 36
        versionCode          = 1
        versionName          = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled    = true
            isShrinkResources  = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    }
    // composeOptions block is no longer strictly required when using the plugin,
    // but you can still specify the compiler extension version if needed:
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.3"
    }
}

dependencies {
    // Android core
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")

    // TensorFlow Lite
    implementation("org.tensorflow:tensorflow-lite:2.15.0")

    // Compose BOM for aligned versions
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.8.0")
//    implementation(libs.androidx.monitor)

    testImplementation("junit:junit:4.13.2")// Or the latest version
    androidTestImplementation ("junit:junit:4.13.2") // Or the latest version
    androidTestImplementation ("androidx.test.ext:junit:1.1.5")

//    // Tooling (debug only)
//    debugImplementation("androidx.compose.ui:ui-tooling")
//    debugImplementation("androidx.compose.ui:ui-test-manifest")
}




////implementation(libs.androidx.runtime.android)
////implementation(libs.androidx.foundation.android)
////implementation(libs.androidx.material3.android)