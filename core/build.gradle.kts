plugins {
    kotlin("jvm") version "2.0.21"
    application
}

repositories { mavenCentral() }

dependencies {
    // org.json is built into Android, so the same code runs in the app unchanged.
    implementation("org.json:json:20240303")
    testImplementation(kotlin("test"))
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

application { mainClass.set("gh.scamcheck.EvaluateKt") }

tasks.test { useJUnitPlatform() }

tasks.named<JavaExec>("run") { workingDir = rootProject.projectDir }
