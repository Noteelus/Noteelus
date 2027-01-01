// The cipher of encrypted containers (keys, sealed pieces and files, the recovery key) and the
// hash of the app lock's password. No Compose, no database: bytes in, bytes out
plugins {
    id("noteelus.kmp.library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
        }
        iosTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        wasmJsMain.dependencies {
            // The browser's SubtleCrypto answers with promises
            implementation(libs.kotlinx.coroutines.core)
        }
    }
}
