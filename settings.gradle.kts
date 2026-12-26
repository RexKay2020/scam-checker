rootProject.name = "scam-checker"

include("core")

// The Android app needs Google's Android SDK. Machines without it (like a plain Java computer) still build and test core.
val hasAndroidSdk = System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null ||
    file("local.properties").let { it.exists() && it.readText().contains("sdk.dir") }
if (hasAndroidSdk) include("app")
