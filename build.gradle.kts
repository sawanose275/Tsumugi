plugins {
    id("com.android.application") version "8.13.2" apply false
    id("com.android.library") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.2.21" apply false
    id("org.jetbrains.compose") version "1.10.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.21" apply false
    id("com.google.devtools.ksp") version "2.2.21-2.0.5" apply false
    id("androidx.room") version "2.7.1" apply false
}

// Build inputs only. Never package local credentials, previews or app data.
tasks.register<Zip>("sourceBundle") {
    archiveFileName.set("Tsumugi-source.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    from(rootDir) {
        include("LICENSE", "NOTICE.md", "DISCLAIMER.md", "README.md",
            "build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat",
            "docs/**",
            "gradle/wrapper/*", "gradle/gradle-daemon-jvm.properties",
            "app/build.gradle.kts", "app/proguard-rules.pro", "app/src/**",
            "shared/build.gradle.kts", "shared/src/**", "shared/schemas/**",
            ".github/workflows/android.yml",
            "benchmark/build.gradle.kts", "benchmark/src/**")
        exclude("**/*.keystore", "**/*.jks", "**/*.p12", "**/*.pem",
            "**/keystore.properties", "**/local.properties", "**/*.bak", "**/*.log", "**/*.tmp")
    }
}
