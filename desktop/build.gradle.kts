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

sourceSets.main {
    resources.srcDir(generateDesktopVersionResource)
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":sharedUi"))

    implementation(compose.desktop.currentOs.substringBeforeLast(':') + ":$CMP_DESKTOP")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")

    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "com.music.openchord.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "OpenChord"
            packageVersion = appVersionName
            description = "OpenChord Desktop Music Player"
            vendor = "OpenChord"

            windows {
                menuGroup = "OpenChord"
                upgradeUuid = "b8c4e7a2-5c31-4f9e-8b1a-7d3e9f2a1c40"
            }

            linux {
                packageName = "openchord"
            }
        }
    }
}
