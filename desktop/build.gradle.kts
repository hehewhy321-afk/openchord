import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

val CMP_DESKTOP =
    if (System.getProperty("os.name").contains("Windows", ignoreCase = true)) "1.10.3" else "1.12.0"

val appVersionName = rootProject.extra["bitchordVersionName"] as String

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

val generateDesktopVersionResource by tasks.registering {
    val outDir = layout.buildDirectory.dir("generated/resources/desktopVersion")
    inputs.property("versionName", appVersionName)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile
        dir.mkdirs()
        dir.resolve("openchord-version.properties").writeText("versionName=$appVersionName\n")
    }
}

val syncMpvAppResources by tasks.registering(Sync::class) {
    val mpvBin = layout.buildDirectory.dir("mpv-stage/bin")
    from(mpvBin) {
        include("*.exe", "*.dll", "*.com")
    }
    into(layout.buildDirectory.dir("app-resources/windows/bin"))
}

tasks.matching { it.name == "prepareAppResources" }.configureEach {
    dependsOn(syncMpvAppResources)
}

sourceSets.main {
    resources.srcDir(generateDesktopVersionResource)
}

val javafxVersion = "21.0.5"
val javafxPlatform = when {
    System.getProperty("os.name").contains("Windows", ignoreCase = true) -> "win"
    System.getProperty("os.name").contains("Mac", ignoreCase = true) ->
        if (System.getProperty("os.arch").contains("aarch64", ignoreCase = true)) "mac-aarch64" else "mac"
    else -> "linux"
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":sharedUi"))

    implementation(compose.desktop.currentOs.substringBeforeLast(':') + ":$CMP_DESKTOP")
    // Match CMP 1.10.3's Material3 (sharedUi pins 1.7.3 for Android compat, which crashes against foundation-layout 1.10.3).
    implementation("org.jetbrains.compose.material3:material3:1.9.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    implementation("io.coil-kt.coil3:coil-svg:3.0.4")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.3")
    implementation("io.github.dokar3:quickjs-kt-jvm:1.0.14")
    implementation("org.mozilla:rhino:1.8.1")
    implementation("org.mozilla:rhino-engine:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("com.github.hypfvieh:dbus-java-core:5.2.0")
    implementation("com.github.hypfvieh:dbus-java-transport-native-unixsocket:5.2.0")
    implementation("net.java.dev.jna:jna-platform:5.19.1")
    implementation("com.hierynomus:smbj:0.15.0")
    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation("org.jmdns:jmdns:3.5.9")

    implementation("org.openjfx:javafx-base:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-graphics:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-controls:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-web:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-media:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-swing:$javafxVersion:$javafxPlatform")

    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("io.ktor:ktor-server-cio:3.5.2")
    testImplementation("io.ktor:ktor-server-websockets:3.5.2")
}

compose.desktop {
    application {
        mainClass = "com.music.openchord.desktop.MainKt"
        jvmArgs("-Xms64m", "-Xmx768m", "-Dsun.awt.noerasebackground=true")

        buildTypes.release.proguard {
            // ProGuard chokes on OpenJFX modular jars, JNA, Rhino, smbj, and dbus-java reflection;
            // jpackage already trims the bundled JRE runtime via jlink.
            isEnabled.set(false)
        }

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Rpm)
            appResourcesRootDir.set(layout.buildDirectory.dir("app-resources"))
            packageName = "OpenChord"
            packageVersion = appVersionName
            description = "OpenChord Desktop Music Player"
            vendor = "OpenChord"
            modules(
                "java.management",
                "java.naming",
                "java.net.http",
                "java.scripting",
                "java.security.jgss",
                "jdk.httpserver",
                "jdk.jfr",
                "jdk.jsobject",
                "jdk.security.auth",
                "jdk.unsupported",
                "jdk.unsupported.desktop",
                "jdk.xml.dom",
            )

            windows {
                console = false
                shortcut = true
                menu = true
                perUserInstall = true
                dirChooser = true
                menuGroup = "OpenChord"
                upgradeUuid = "b8c4e7a2-5c31-4f9e-8b1a-7d3e9f2a1c40"
                iconFile.set(file("packaging/windows/openchord.ico"))
            }

            linux {
                iconFile.set(file("packaging/linux/openchord.png"))
            }
        }
    }
}
