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
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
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
                menuGroup = "Noteelus"
                shortcut = true
                // Installed for the current user, so that no administrator password is asked
                perUserInstall = true
                // Never change it: Windows reads it to replace an older Noteelus by a newer one
                upgradeUuid = "9E126FA7-BA31-47BD-A54F-86314AD5F7F0"
            }
        }
    }
}
