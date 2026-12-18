import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.0"
    id("org.jetbrains.compose") version "1.7.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
}

group = "com.auramusic.desktop"
version = "1.0.0"

repositories {
    mavenCentral()
    google()
    maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
}

val osName = System.getProperty("os.name").lowercase()
val javafxClassifier = when {
    osName.contains("win") -> "win"
    osName.contains("mac") -> {
        if (System.getProperty("os.arch").lowercase().contains("aarch64")) "mac-aarch64" else "mac"
    }
    else -> "linux"
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")

    // Native audio playback (MP3, AAC/M4A, WAV, HTTP/HTTPS streams) for Windows/Desktop
    implementation("org.openjfx:javafx-base:21.0.5:$javafxClassifier")
    implementation("org.openjfx:javafx-graphics:21.0.5:$javafxClassifier")
    implementation("org.openjfx:javafx-media:21.0.5:$javafxClassifier")
}

kotlin {
    jvmToolchain(21)
}

compose.desktop {
    application {
        mainClass = "com.auramusic.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "AuraMusic"
            packageVersion = "1.0.0"
            description = "AuraMusic — Liquid Glass Music Player for Windows"
            vendor = "AuraMusic"
            copyright = "© 2026 AuraMusic"
            includeAllModules = true

            windows {
                menuGroup = "AuraMusic"
                shortcut = true
                perUserInstall = true
                dirChooser = true
                upgradeUuid = "9b2a4d6e-7c51-4e82-9a3c-4f2d8b1e6a73"
            }
        }
    }
}
