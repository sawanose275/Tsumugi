import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            freeCompilerArgs.addAll(
                "-opt-in=org.koitharu.kotatsu.parsers.InternalParsersApi",
                "-opt-in=org.koitharu.kotatsu.parsers.DirectParsersAccess",
                "-opt-in=kotlin.time.ExperimentalTime"
            )
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            freeCompilerArgs.addAll(
                "-opt-in=org.koitharu.kotatsu.parsers.InternalParsersApi",
                "-opt-in=org.koitharu.kotatsu.parsers.DirectParsersAccess",
                "-opt-in=kotlin.time.ExperimentalTime"
            )
        }
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                api(compose.runtime)
                api(compose.foundation)
                api(compose.material3)
                api(compose.materialIconsExtended)
                api(compose.ui)
                api(compose.components.resources)

                api("org.jetbrains.androidx.navigation:navigation-compose:2.9.2")
                api("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.9.6")
                api("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.6")

                val roomVersion = "2.7.1"
                api("androidx.room:room-runtime:$roomVersion")
                api("androidx.sqlite:sqlite-bundled:2.5.1")
                api("androidx.collection:collection:1.5.0")

                val serializationVersion = "1.9.0"
                api("org.jetbrains.kotlinx:kotlinx-serialization-json:$serializationVersion")
                api("org.jetbrains.kotlinx:kotlinx-serialization-json-okio:$serializationVersion")
                api("org.jetbrains.kotlinx:kotlinx-serialization-protobuf:$serializationVersion")
                api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")

                val coilVersion = "3.3.0"
                api("io.coil-kt.coil3:coil-compose:$coilVersion")
                api("io.coil-kt.coil3:coil-network-okhttp:$coilVersion")
            }
        }

        val jvmSharedMain by creating {
            dependsOn(commonMain)
            dependencies {
                val okhttpVersion = "5.3.2"
                api("com.squareup.okhttp3:okhttp:$okhttpVersion")
                api("com.squareup.okhttp3:okhttp-brotli:$okhttpVersion")
                api("com.squareup.okhttp3:okhttp-zstd:$okhttpVersion")
                api("com.squareup.okhttp3:okhttp-dnsoverhttps:$okhttpVersion")
                api("com.squareup.okhttp3:logging-interceptor:$okhttpVersion")
                api("org.jsoup:jsoup:1.21.2")
                api("io.reactivex:rxjava:1.3.8")
                api("com.github.mihonapp:injekt:91edab2317")
            }
        }

        val androidMain by getting {
            dependsOn(jvmSharedMain)
            dependencies {
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.preference:preference-ktx:1.2.1")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
                val media3Version = "1.5.1"
                implementation("androidx.media3:media3-exoplayer:$media3Version")
                implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
                implementation("androidx.media3:media3-datasource-okhttp:$media3Version")
                implementation("androidx.media3:media3-ui:$media3Version")
                implementation("androidx.work:work-runtime-ktx:2.10.0")
            }
        }

        val desktopMain by getting {
            dependsOn(jvmSharedMain)
            dependencies {
                api(project(":desktop-android-compat"))
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
                implementation("io.github.dokar3:quickjs-kt:1.0.0-alpha13")
                implementation("uk.co.caprica:vlcj:4.11.0")
                implementation("org.json:json:20250517")
            }
        }

        val desktopTest by getting {
            dependencies {
                implementation("junit:junit:4.13.2")
            }
        }
    }
}

android {
    namespace = "com.tsumugi.shared"
    compileSdk = 35
    defaultConfig {
        minSdk = 24
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.2")
    add("kspAndroid", "androidx.room:room-compiler:2.7.1")
    add("kspDesktop", "androidx.room:room-compiler:2.7.1")
}
