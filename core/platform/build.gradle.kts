// What the app asks of the machine it runs on: the files of its data folder, the key store, the
// clipboard, zip archives, PDF pages, sound and video, links and mail, crash traces. Nothing here
// knows what a note is
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        val nonWebMain = getByName("nonWebMain")
        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(nonWebMain)
            dependencies {
                implementation(libs.commons.compress)
                implementation(libs.tukaani.xz)
                implementation(libs.unrar5j)
            }
        }
        getByName("desktopMain").dependsOn(jvmSharedMain)
        androidMain.get().dependsOn(jvmSharedMain)

        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.resources)
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(projects.core.filekit)
            implementation(projects.core.designsystem)
            implementation(projects.core.notee)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.okio)
            implementation(libs.coil.compose)
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.media3.exoplayer)
            implementation(libs.mlkit.text.recognition)
            implementation(libs.mlkit.text.recognition.chinese)
        }
        desktopMain.dependencies {
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.jna)
            implementation(libs.jna.platform)
            implementation(libs.apache.pdfbox)
            // The app brings JavaFX itself, with the natives of the platform it is packaged for
            javaFxModules.forEach { compileOnly("org.openjfx:javafx-$it:${libs.versions.javafx.get()}:$javaFxPlatform") { isTransitive = false } }
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(libs.ktor.client.mock)
            javaFxModules.forEach { implementation("org.openjfx:javafx-$it:${libs.versions.javafx.get()}:$javaFxPlatform") { isTransitive = false } }
        }
    }
}

// The two native libraries of the Mac that this module binds with JNA (MacAvVideoPlayer,
// MacNativeLibrary): the video player on AVFoundation, and the screen capture with what else is
// asked of AppKit (shortcuts, notifications, start at login, text read in a picture). Built here,
// for both processors, and carried in this module's jar, so that any module's tests find them.
// Skipped on another system, where nothing loads them
val macAvResourcesDir = layout.buildDirectory.dir("generated/macAvResources")
val macAvSource = file("src/desktopMain/native/macos/noteelus_avplayer.m")
val compileMacAvPlayerDylib = tasks.register<Exec>("compileMacAvPlayerDylib") {
    onlyIf { System.getProperty("os.name").lowercase().contains("mac") }
    inputs.file(macAvSource)
    outputs.dir(macAvResourcesDir)
    doFirst {
        macAvResourcesDir.get().dir("macos").asFile.mkdirs()
    }
    val outDylib = macAvResourcesDir.get().file("macos/libnoteelus_avplayer.dylib").asFile.absolutePath
    commandLine(
        "sh",
        "-c",
        """
        clang -Wall -arch arm64 -arch x86_64 -mmacosx-version-min=11.0 -shared -fobjc-arc -O2 \
            -framework Foundation -framework AVFoundation -framework CoreMedia -framework CoreVideo \
            -framework CoreGraphics -framework CoreImage -framework QuartzCore -framework CoreText \
            -install_name @rpath/libnoteelus_avplayer.dylib \
            "${macAvSource.absolutePath}" -o "$outDylib" && \
        codesign --force --sign - "$outDylib"
        """.trimIndent(),
    )
}
kotlin.sourceSets.getByName("desktopMain").resources.srcDir(compileMacAvPlayerDylib.map { macAvResourcesDir.get() })

val macCaptureResourcesDir = layout.buildDirectory.dir("generated/macCaptureResources")
val macCaptureSource = file("src/desktopMain/native/macos/noteelus_capture.m")
val compileMacCaptureDylib = tasks.register<Exec>("compileMacCaptureDylib") {
    onlyIf { System.getProperty("os.name").lowercase().contains("mac") }
    inputs.file(macCaptureSource)
    outputs.dir(macCaptureResourcesDir)
    doFirst {
        macCaptureResourcesDir.get().dir("macos").asFile.mkdirs()
    }
    val outDylib = macCaptureResourcesDir.get().file("macos/libnoteelus_capture.dylib").asFile.absolutePath
    commandLine(
        "sh",
        "-c",
        """
        clang -Wall -arch arm64 -arch x86_64 -mmacosx-version-min=11.0 -shared -fobjc-arc -O2 \
            -framework Foundation -framework AppKit -framework CoreGraphics -framework Carbon -framework AVFoundation \
            -framework CoreMedia -framework CoreVideo -framework AudioToolbox -framework Vision \
            -framework WebKit -framework QuartzCore -framework ImageIO -framework UserNotifications \
            -framework CoreText \
            -weak_framework ScreenCaptureKit -weak_framework ServiceManagement \
            -install_name @rpath/libnoteelus_capture.dylib \
            "${macCaptureSource.absolutePath}" -o "$outDylib" && \
        codesign --force --sign - "$outDylib"
        """.trimIndent(),
    )
}
kotlin.sourceSets.getByName("desktopMain").resources.srcDir(compileMacCaptureDylib.map { macCaptureResourcesDir.get() })
