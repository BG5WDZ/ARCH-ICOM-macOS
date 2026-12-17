import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.ui)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.json:json:20250517")
    implementation("uk.me.g4dpz:predict4java:1.2.2")
    testImplementation("junit:junit:4.13.2")
}

// Build the arm64 C/C++ decoders (ft8_lib, wsprd, fldigi, JS8Call, JTTY, codec2, Dire Wolf, RADE/Opus)
// with the host toolchain and bundle the resulting dylibs into the application JAR.
val nativeBuildDir = layout.buildDirectory.dir("native/cmake")
val nativeResourceDir = layout.buildDirectory.dir("generated/native-resources")
val javaHomeForJni = System.getProperty("java.home")

val configureNative by tasks.registering(Exec::class) {
    workingDir(rootProject.projectDir)
    environment("JAVA_HOME", javaHomeForJni)
    commandLine(
        "cmake", "-S", file("src/main/cpp").absolutePath,
        "-B", nativeBuildDir.get().asFile.absolutePath,
        "-DCMAKE_BUILD_TYPE=Release",
        "-DJAVA_HOME=$javaHomeForJni",
        "-DCMAKE_OSX_ARCHITECTURES=arm64",
    )
}

val buildNativeMac by tasks.registering(Exec::class) {
    dependsOn(configureNative)
    workingDir(rootProject.projectDir)
    commandLine("cmake", "--build", nativeBuildDir.get().asFile.absolutePath, "--config", "Release", "--parallel", "4")
}

val copyNativeMac by tasks.registering(Copy::class) {
    dependsOn(buildNativeMac)
    from(nativeBuildDir.map { dir ->
        fileTree(dir) { include("libhamdigital.dylib", "libhamrade.dylib") }
    })
    into(nativeResourceDir.map { it.dir("native/macos-arm64") })
}

sourceSets.main {
    resources.srcDir(nativeResourceDir)
}

tasks.named("processResources") { dependsOn(copyNativeMac) }

compose.desktop {
    application {
        mainClass = "uk.hamdigital.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.AppImage, TargetFormat.Dmg)
            packageName = "ARCH-ICOM"
            packageVersion = "3.2.10"
            description = "ARCH-ICOM direct remote control for Icom radios (macOS port)"
            macOS {
                bundleID = "uk.hamdigital.archicom"
                dockName = "ARCH-ICOM"
                // macOS requires a usage description before an app may access the microphone (TCC prompt).
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key>
                        <string>ARCH-ICOM 需要使用麦克风采集语音并发送到电台（语音发射 / 麦克风测试）。</string>
                    """.trimIndent()
                }
                // Hardened runtime (jpackage default) blocks microphone access unless this entitlement is present.
                entitlementsFile.set(file("entitlements.plist"))
                runtimeEntitlementsFile.set(file("entitlements.plist"))
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
