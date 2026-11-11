import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "com.melanoxy.noteelus.composeapp"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
        androidResources {
            enable = true
        }
    }
    
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }
    
    jvm("desktop")
    
    sourceSets {
        val desktopMain = getByName("desktopMain")
        val desktopTest = getByName("desktopTest")

        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material)
            implementation(libs.compose.material3)
            implementation(libs.compose.material.icons.core)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            // Coroutines
            implementation(libs.kotlinx.coroutines.core)
            // DI with Koin
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.composeVM)
            // Navgraph
            implementation(libs.navigation.compose)
            implementation(libs.navigationevent.compose)
            // Compottie (lottie)
            implementation(libs.compottie)
            //Room
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
            //kotkinx serialization
            implementation(libs.kotlinx.serialization.json)
            // coil
            implementation(libs.coil.compose)
            // ktor, the network of the api fences
            implementation(libs.ktor.client.core)
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }

        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.navigationevent.compose)
            //Koin
            implementation(libs.koin.android) // for context access mostly
            implementation(libs.ktor.client.okhttp)
        }

        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            // Splitpane
            implementation(libs.compose.splitpane)
            // jna
            implementation(libs.jna)
            implementation(libs.jna.platform)
            implementation(libs.dbus.java.core)
            implementation(libs.dbus.java.transport.native.unixsocket)
            implementation(libs.ktor.client.java)
        }

        desktopTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }

    }
}

// Each test class in a JVM of its own: what a class leaves behind, like the uncaught coroutine
// exceptions kotlinx-coroutines-test keeps for the next runTest, cannot fail or hide the next one
tasks.named<Test>("desktopTest") {
    forkEvery = 1
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    androidRuntimeClasspath(libs.compose.ui.tooling)
    add("kspAndroid", libs.room.compiler)
    add("kspDesktop", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
}

compose.desktop {
    application {
        mainClass = "com.melanoxy.noteelus.MainKt"

        nativeDistributions {
            // The owner's choice of 3 November: a .pkg on the Mac. The Windows installer is made by
            // NSIS from the app folder (tools/installer/noteelus.nsi), not by jpackage
            targetFormats(TargetFormat.Pkg, TargetFormat.Deb)
            // The name the installed app goes by; its data folder is named apart, in appDataDirectory()
            packageName = "Noteelus"
            packageVersion = "1.0.0"
            // The whole Java runtime goes in the installer: a module left out only fails later,
            // when the feature that needs it is first used (an api box, the keychain)
            includeAllModules = true
            macOS {
                bundleID = "com.melanoxy.noteelus"
                // Made from branding/icon-macos.svg, the owner's hashtag
                iconFile.set(project.file("icons/noteelus.icns"))
            }
            windows {
                // Made from branding/icon-square.svg
                iconFile.set(project.file("icons/noteelus.ico"))
            }
        }
    }
}

// The jars of the Windows app, gathered on the Mac for tools/installer/build-windows.sh:
// everything the desktop app runs with, where the drawing library (skiko) built for this
// machine gives way to the one built for Windows
val windowsSkiko by configurations.creating { isTransitive = false }
windowsSkiko.dependencies.addLater(provider {
    val skiko = configurations["desktopRuntimeClasspath"].incoming.resolutionResult.allComponents
        .mapNotNull { it.moduleVersion }
        .first { it.group == "org.jetbrains.skiko" && it.name == "skiko-awt" }
    dependencies.create("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:${skiko.version}")
})

tasks.register<Sync>("windowsAppJars") {
    from(tasks.named("desktopJar"))
    from(configurations["desktopRuntimeClasspath"]) {
        exclude("skiko-awt-runtime-*", "desktop-jvm-*")
    }
    from(windowsSkiko)
    // Two libraries can have a jar of the same name (library-desktop): in one folder each jar is
    // named after its group, module and version, read from its path in Gradle's cache
    eachFile {
        val path = file.toPath().map { it.toString() }
        val cache = path.indexOf("files-2.1")
        if (cache >= 0) name = "${path[cache + 1]}.${path[cache + 2]}-${path[cache + 3]}.jar"
    }
    into(layout.buildDirectory.dir("windows/jars"))
}
