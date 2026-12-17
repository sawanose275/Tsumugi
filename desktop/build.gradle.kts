import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":server"))
    implementation(project(":desktop-android-compat"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")
    testImplementation("junit:junit:4.13.2")
}

val legalDir = layout.buildDirectory.dir("generated/legal")
tasks.register<Sync>("stagePortable") {
    from(tasks.named("jar"))
    from(configurations.runtimeClasspath)
    into(layout.buildDirectory.dir("portable"))
    eachFile {
        if (name.endsWith(".jar") && file.length()<1024 && file.path.contains("org.jetbrains.compose")) exclude()
    }
}
val copyDesktopLegal = tasks.register<Copy>("copyDesktopLegal") {
    from(rootProject.files("LICENSE", "NOTICE.md", "DISCLAIMER.md"))
    into(legalDir.map { it.dir("legal") })
}
sourceSets.named("main") {
    resources.srcDir(legalDir)
}
tasks.named("processResources") { dependsOn(copyDesktopLegal) }

compose.desktop {
    application {
        mainClass = "com.tsumugi.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Dmg)
            packageName = "Tsumugi"
            packageVersion = "1.0.0"
            description = "Tsumugi — Biblioteca pessoal de filmes, séries, animes e mangás"
            vendor = "Tsumugi"
            includeAllModules = true
            windows {
                menuGroup = "Tsumugi"
                perUserInstall = true
                upgradeUuid = "8d8b7454-3f62-4c22-8f6b-1e5c8e8a4a01"
            }
        }
    }
}
