// The app's own updates (the manifest, its checks, the delta patcher of each platform) and the
// installer of the phone app that the desktop offers by QR code
plugins {
    id("noteelus.kmp.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.filekit)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            // Zstandard JNI bindings (AAR for Android jniLibs/*.so) for NBDZ delta updates
            implementation("com.github.luben:zstd-jni:${libs.versions.zstd.jni.get()}@aar")
        }
        desktopMain.dependencies {
            // Zstandard JNI bindings for NBDZ delta updates
            implementation(libs.zstd.jni)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(libs.ktor.client.mock)
        }
    }
}
