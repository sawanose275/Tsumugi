plugins {
    id("com.android.application") version "8.13.2" apply false
    id("com.android.library") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.2.21" apply false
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
        include("LICENSE", "NOTICE.md", "DISCLAIMER.md", "README.md", ".gitignore",
            "build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat",
            "docs/**",
            "gradle/wrapper/*", "gradle/gradle-daemon-jvm.properties",
            "app/build.gradle.kts", "app/proguard-rules.pro", "app/src/**", "app/schemas/**",
            "shared/build.gradle.kts", "shared/src/**", "shared/schemas/**",
            "desktop/build.gradle.kts", "desktop/src/**",
            "server/build.gradle.kts", "server/src/**", "server/Dockerfile", "server/README.md", "server/package-windows.ps1",
            "web/*.js", "web/*.css", "web/*.html", "web/*.jpg", "web/*.svg", "web/*.txt", "web/README.md", "tools/extensions/**", "worker/*.mjs", "worker/README.md",
            "desktop-android-compat/build.gradle.kts", "desktop-android-compat/src/**",
            "benchmark/build.gradle.kts", "benchmark/src/**")
        exclude("**/*.keystore", "**/*.jks", "**/local.properties")
    }
}
