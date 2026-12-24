import java.util.Properties

// Ids without versions: build-logic gives the plugins, at the versions of gradle/libs.versions.toml
plugins {
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseKeystorePropsFile = file(
    System.getenv("NOTEELUS_ANDROID_KEYSTORE_PROPS")
        ?: "${System.getProperty("user.home")}/.noteelus/signing/android-keystore.properties"
)
val releaseKeystoreProps = Properties().apply {
    if (releaseKeystorePropsFile.isFile) {
        releaseKeystorePropsFile.inputStream().use(::load)
    }
}
val releaseStoreFilePath = releaseKeystoreProps.getProperty("storeFile")?.trim().orEmpty()
val hasReleaseKeystore = releaseStoreFilePath.isNotEmpty() && file(releaseStoreFilePath).isFile

android {
    namespace = "com.melanoxy.noteelus"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.melanoxy.noteelus"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 292
        versionName = "1.0.291"
    }
    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(releaseStoreFilePath)
                storePassword = releaseKeystoreProps.getProperty("storePassword")
                keyAlias = releaseKeystoreProps.getProperty("keyAlias")
                keyPassword = releaseKeystoreProps.getProperty("keyPassword")
            }
        }
    }
    packaging {
        jniLibs {
            // Compressed in the .apk: ML Kit's reader of pictures is 11 MB for each processor. The app
            // carries it for the phones and the 64-bit Chromebooks, not for the old 32-bit x86
            useLegacyPackaging = true
            excludes += "lib/x86/libmlkit_google_ocr_pipeline.so"
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        dex {
            useLegacyPackaging = false
        }
    }
    buildTypes {
        getByName("release") {
            // The released app is shrunk by R8: code and resources no path reaches are left out
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Uses the local release keystore when provisioned (~/.noteelus/signing); falls back to debug otherwise
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(projects.composeApp)
    // The modules MainApplication and MainActivity name themselves
    implementation(projects.core.common)
    implementation(projects.core.designsystem)
    implementation(projects.core.filekit)
    implementation(projects.core.platform)
    implementation(projects.data.notes)
    implementation(projects.data.drive)
    implementation(projects.data.agenda)
    implementation(projects.feature.shell)
    implementation(libs.androidx.activity.compose)
    // MainActivity is a FragmentActivity: BiometricPrompt shows from one
    implementation(libs.androidx.fragment)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.koin.android)
    debugImplementation(libs.compose.ui.tooling)
}
