import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "gh.scamcheck.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "gh.scamcheck.app"
        minSdk = 26 // Android 8
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The rules, link lists, explanations and scam cards ship inside the app, so checks work offline.
    sourceSets["main"].assets.srcDirs("../knowledge")

    buildTypes {
        release { isMinifyEnabled = false }
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    // Android has org.json built in, so core's copy is left out.
    implementation(project(":core")) { exclude(group = "org.json", module = "json") }

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")

    // Reads the words in a screenshot on the phone. The bundled model works with no internet.
    implementation("com.google.mlkit:text-recognition:16.0.1")
}
