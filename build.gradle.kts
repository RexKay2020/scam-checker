// All Gradle plugins load here, once, so the Kotlin and Android plugins can see each other.
buildscript {
    val hasAndroidSdk = System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null ||
        rootProject.file("local.properties").let { it.exists() && it.readText().contains("sdk.dir") }
    repositories {
        gradlePluginPortal()
        mavenCentral()
        if (hasAndroidSdk) google()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.0.21")
        if (hasAndroidSdk) {
            classpath("com.android.tools.build:gradle:8.7.3")
            classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.0.21")
        }
    }
}

allprojects {
    repositories {
        mavenCentral()
        if (System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null ||
            rootProject.file("local.properties").let { it.exists() && it.readText().contains("sdk.dir") }) {
            google()
        }
    }
}
