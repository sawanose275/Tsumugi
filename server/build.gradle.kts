plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":shared"))
    implementation(project(":desktop-android-compat"))
    constraints { implementation("org.jetbrains.compose.material:material-ripple-desktop:1.10.0") }
    implementation("io.netty:netty-codec-http:4.1.110.Final")
    implementation("org.json:json:20250517")
    testImplementation("junit:junit:4.13.2")
}

application {
    mainClass.set("com.tsumugi.server.MainKt")
    applicationName = "tsumugi-server"
}
tasks.processResources {
    from(rootProject.file("web")) {
        include("index.html", "style.css", "app.js", "server.js", "sources.js", "converter.js", "extensions.js", "repositories.js", "native-sources.js", "native-ui.js", "icon.svg", "vale.jpg", "capas.jpg", "sw.js", "LICENSE.txt")
        into("web")
    }
}
distributions.main {
    contents {
        from(rootProject.files("LICENSE", "NOTICE.md", "DISCLAIMER.md", "server/README.md"))
        // Compose publishes empty forwarding jars with the same name as the AndroidX runtime.
        eachFile {
            if (name.endsWith(".jar") && file.length()<1024 && file.path.contains("org.jetbrains.compose")) exclude()
        }
    }
}
tasks.startScripts {
    doLast {
        windowsScript.writeText(windowsScript.readText().replace(Regex("(?m)^set CLASSPATH=.*$")) { "set CLASSPATH=%APP_HOME%\\lib\\*" })
    }
}
