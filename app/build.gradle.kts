import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.InputStream
import java.util.zip.ZipInputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.tsumugi.app"
    compileSdk = 35
    if (providers.gradleProperty("performanceTests").isPresent) {
        sourceSets.getByName("release").manifest.srcFile("src/performance/AndroidManifest.xml")
    }

    defaultConfig {
        applicationId = "com.tsumugi.app"
        minSdk = 24
        targetSdk = 35
        versionCode = providers.gradleProperty("tsumugiVersionCode").orNull?.toInt() ?: 2
        versionName = "1.0." + (requireNotNull(versionCode) - 1)

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (providers.gradleProperty("useLocalSigning").isPresent) {
                signingConfig = signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            freeCompilerArgs.addAll(
                "-opt-in=org.koitharu.kotatsu.parsers.InternalParsersApi",
                "-opt-in=org.koitharu.kotatsu.parsers.DirectParsersAccess",
                "-opt-in=kotlin.time.ExperimentalTime"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            merges += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":shared"))
    testImplementation("junit:junit:4.13.2")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    val coilVersion = "3.3.0"
    implementation("io.coil-kt.coil3:coil-compose:$coilVersion")
    implementation("io.coil-kt.coil3:coil-network-okhttp:$coilVersion")

    // Java 8+ desugaring (required for dynamically loaded external parser .jar packs)
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.2")
}

// Package the actual notices shipped by dependencies, including nested AAR classes.
listOf("debug", "release").forEach { variant ->
    val assets = layout.buildDirectory.dir("generated/legal/$variant")
    android.sourceSets.getByName(variant).assets.srcDir(assets)
    val deps = providers.provider {
        configurations.getByName("${variant}RuntimeClasspath").incoming.artifactView {
            componentFilter { it is org.gradle.api.artifacts.component.ModuleComponentIdentifier }
        }.artifacts
    }
    val documents = listOf("LICENSE", "NOTICE.md", "DISCLAIMER.md").map { rootProject.file(it) }
    val generate = tasks.register("legalAssets${variant.replaceFirstChar { it.uppercase() }}") {
        inputs.files(documents)
        outputs.dir(assets)
        doLast {
            val out = assets.get().dir("legal").asFile.apply { mkdirs() }
            documents.forEach { it.copyTo(out.resolve(it.name), overwrite = true) }
            val notices = linkedMapOf<String, MutableSet<String>>()
            val names = sortedSetOf<String>()
            fun scan(input: InputStream, module: String, nested: Boolean) {
                ZipInputStream(input).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val name = entry.name.substringAfterLast('/').uppercase()
                        if (name.matches(Regex("(LICENSE|LICENCE|NOTICE|COPYING|AL2[.]0|LGPL2[.]1)([-._].*)?"))) {
                            val body = zip.readBytes().toString(Charsets.UTF_8).trim()
                            if (body.isNotEmpty()) notices.getOrPut(body) { sortedSetOf() }.add(module)
                        } else if (nested && entry.name.endsWith(".jar")) {
                            scan(zip.readBytes().inputStream(), module, false)
                        }
                    }
                }
            }
            deps.get().artifacts.sortedBy { it.id.componentIdentifier.displayName }.forEach {
                val module = it.id.componentIdentifier.displayName
                names.add(module)
                if (it.file.extension in setOf("jar", "aar")) scan(it.file.inputStream().buffered(), module, it.file.extension == "aar")
            }
            out.resolve("dependencies.txt").bufferedWriter().use { writer ->
                writer.appendLine(names.joinToString("\n"))
                notices.forEach { (text, modules) ->
                    writer.appendLine("\n---\n" + modules.joinToString("\n") + "\n\n" + text)
                }
            }
        }
    }
    val suffix = variant.replaceFirstChar { it.uppercase() }
    tasks.matching { it.name == "pre${suffix}Build" || it.name == "merge${suffix}Assets" ||
        (it.name.contains(suffix) && it.name.contains("lint", ignoreCase = true))
    }.configureEach { dependsOn(generate) }
}
