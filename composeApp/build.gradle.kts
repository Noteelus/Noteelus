import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.kotlin.serialization)
}

// The Desktop client's secret of the Google sign-in reaches the app by the build only: from
// local.properties (google.desktop.clientSecret=), or else the environment variable
// NOTEELUS_GOOGLE_DESKTOP_SECRET. It is never in git. Without it the build still works, the constant
// is empty, and the app says Drive is not set up in this build
@org.gradle.work.DisableCachingByDefault(because = "Embeds local OAuth secret")
abstract class DriveSecretSource : DefaultTask() {
    @get:Input abstract val secret: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        val escaped = secret.get().map { if (it == '\\' || it == '"' || it == '$') "\\$it" else "$it" }.joinToString("")
        val folder = outputDir.get().asFile.resolve("com/melanoxy/noteelus/data/drive")
        folder.mkdirs()
        folder.resolve("DriveBuildSecret.kt").writeText(
            "package com.melanoxy.noteelus.data.drive\n\n" +
                "// Written by the build from local.properties or the environment, never kept in git\n" +
                "internal const val GOOGLE_DESKTOP_CLIENT_SECRET = \"$escaped\"\n"
        )
    }
}

val driveSecretSource = tasks.register<DriveSecretSource>("driveSecretSource") {
    val localPropertiesFile = rootProject.file("local.properties").takeIf { it.isFile }
        ?: rootProject.projectDir.parentFile?.parentFile?.parentFile?.resolve("local.properties")?.takeIf { it.isFile }
        ?: rootProject.file("local.properties")
    val fromLocalProperties = providers.fileContents(rootProject.layout.projectDirectory.file(localPropertiesFile.absolutePath))
        .asText.map { text ->
            Properties().apply { load(text.reader()) }.getProperty("google.desktop.clientSecret").orEmpty().trim()
        }.filter { it.isNotEmpty() }
    val fromEnvironment = providers.environmentVariable("NOTEELUS_GOOGLE_DESKTOP_SECRET").map { it.trim() }
    secret.set(fromLocalProperties.orElse(fromEnvironment).orElse(""))
    outputDir.set(layout.buildDirectory.dir("generated/driveSecret/kotlin"))
}

// Public Google Web OAuth Client ID (SPA, no client secret) and referrer-restricted Drive API key
// for public "Shared with me" CORS downloads. Injected from local.properties or environment variables.
abstract class WebConfigSource : DefaultTask() {
    @get:Input abstract val webClientId: Property<String>
    @get:Input abstract val webApiKey: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        fun esc(s: String) = s.map { if (it == '\\' || it == '"' || it == '$') "\\$it" else "$it" }.joinToString("")
        val folder = outputDir.get().asFile.resolve("com/melanoxy/noteelus/data/drive")
        folder.mkdirs()
        folder.resolve("WebBuildConfig.kt").writeText(
            "package com.melanoxy.noteelus.data.drive\n\n" +
                "// Written by the build from local.properties or the environment\n" +
                "internal const val GOOGLE_WEB_CLIENT_ID = \"${esc(webClientId.get())}\"\n" +
                "internal const val GOOGLE_WEB_API_KEY = \"${esc(webApiKey.get())}\"\n"
        )
    }
}

val webConfigSource = tasks.register<WebConfigSource>("webConfigSource") {
    val localPropertiesFile = rootProject.file("local.properties").takeIf { it.isFile }
        ?: rootProject.projectDir.parentFile?.parentFile?.parentFile?.resolve("local.properties")?.takeIf { it.isFile }
        ?: rootProject.file("local.properties")
    fun prop(key: String) = providers.fileContents(rootProject.layout.projectDirectory.file(localPropertiesFile.absolutePath))
        .asText.map { text ->
            Properties().apply { load(text.reader()) }.getProperty(key).orEmpty().trim()
        }.filter { it.isNotEmpty() }
    webClientId.set(
        prop("google.web.clientId")
            .orElse(providers.environmentVariable("NOTEELUS_GOOGLE_WEB_CLIENT_ID").map { it.trim() })
            .orElse("")
    )
    webApiKey.set(
        prop("google.web.apiKey")
            .orElse(providers.environmentVariable("NOTEELUS_GOOGLE_WEB_API_KEY").map { it.trim() })
            .orElse("")
    )
    outputDir.set(layout.buildDirectory.dir("generated/webConfig/kotlin"))
}

// Fetches pinned @sqlite.org/sqlite-wasm and pdfjs-dist static browser assets into build/ so
// third-party binaries are never committed to the private git repo.
abstract class DownloadWebVendorAssets : DefaultTask() {
    @get:Input abstract val sqliteWasmVersion: Property<String>
    @get:Input abstract val pdfJsVersion: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun fetch() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        val sqliteDir = out.resolve("vendor/sqlite").apply { mkdirs() }
        val pdfDir = out.resolve("vendor/pdfjs").apply { mkdirs() }
        val script = """
            import urllib.request, tarfile, io, os, sys
            sqlite_ver, pdf_ver, sqlite_out, pdf_out = sys.argv[1:5]
            def extract(url, prefix, dest, skip_names=()):
                data = urllib.request.urlopen(url, timeout=60).read()
                with tarfile.open(fileobj=io.BytesIO(data), mode="r:gz") as tf:
                    for m in tf.getmembers():
                        if not m.isfile() or not m.name.startswith(prefix):
                            continue
                        rel = m.name[len(prefix):]
                        if "/" in rel or rel in skip_names or rel.endswith(".map"):
                            continue
                        target = os.path.join(dest, rel)
                        with tf.extractfile(m) as src, open(target, "wb") as dst:
                            dst.write(src.read())
            extract(
                f"https://registry.npmjs.org/@sqlite.org/sqlite-wasm/-/sqlite-wasm-{sqlite_ver}.tgz",
                "package/dist/",
                sqlite_out,
                skip_names=("node.mjs", "index.d.mts", "LICENSE.md"),
            )
            extract(
                f"https://registry.npmjs.org/pdfjs-dist/-/pdfjs-dist-{pdf_ver}.tgz",
                "package/build/",
                pdf_out,
                skip_names=(),
            )
        """.trimIndent()
        val proc = ProcessBuilder(
            "python3", "-c", script,
            sqliteWasmVersion.get(),
            pdfJsVersion.get(),
            sqliteDir.absolutePath,
            pdfDir.absolutePath,
        ).inheritIO().start()
        val code = proc.waitFor()
        check(code == 0) { "Failed to download web vendor assets (exit $code)" }
    }
}

val downloadWebVendorAssets = tasks.register<DownloadWebVendorAssets>("downloadWebVendorAssets") {
    sqliteWasmVersion.set("3.55.0-build1")
    pdfJsVersion.set("6.5.438")
    outputDir.set(layout.buildDirectory.dir("generated/webVendorResources"))
}

// The JavaFX modules the videos need, and the build of them for the machine that builds the app
val javaFxModules = listOf("base", "graphics", "media")
val javaFxPlatform = run {
    val os = System.getProperty("os.name").lowercase()
    val isArm = System.getProperty("os.arch").let { it == "aarch64" || it == "arm64" }
    when {
        "mac" in os -> if (isArm) "mac-aarch64" else "mac"
        "win" in os -> "win"
        else -> if (isArm) "linux-aarch64" else "linux"
    }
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
            freeCompilerArgs.add("-Xbackend-threads=0")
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
    
    jvm("desktop") {
        compilerOptions {
            freeCompilerArgs.add("-Xbackend-threads=0")
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "noteelus.js"
            }
        }
        binaries.executable()
    }

    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate()

    sourceSets {
        val nonWebMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.sqlite.bundled)
            }
        }
        val desktopMain = getByName("desktopMain").apply {
            dependsOn(nonWebMain)
        }
        val desktopTest = getByName("desktopTest")
        desktopMain.kotlin.srcDir(driveSecretSource.map { it.outputDir })
        androidMain.get().dependsOn(nonWebMain)
        iosMain.get().dependsOn(nonWebMain)

        val wasmJsMain = getByName("wasmJsMain")
        wasmJsMain.kotlin.srcDir(webConfigSource.map { it.outputDir })
        wasmJsMain.resources.srcDir(downloadWebVendorAssets.map { it.outputDir })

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
            // Room
            implementation(libs.room.runtime)
            // Okio (explicitly declared for common + wasmJs in-memory filesystem)
            implementation(libs.okio)
            // kotlinx serialization
            implementation(libs.kotlinx.serialization.json)
            // coil
            implementation(libs.coil.compose)
            // ktor, the network of the api fences
            implementation(libs.ktor.client.core)
        }

        wasmJsMain.dependencies {
            implementation(libs.sqlite.web)
            implementation(libs.ktor.client.js)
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
            // the Drive sign-in
            implementation(libs.play.services.auth)
            // the lock's system prompt
            implementation(libs.androidx.biometric)
            implementation(libs.androidx.fragment)
            // background Drive sync surviving app swipe/process death
            implementation(libs.androidx.work.runtime.ktx)
            // in-process buffered video playback (local, encrypted, and Drive progressive streams)
            implementation(libs.androidx.media3.exoplayer)
            // Zstandard JNI bindings (AAR for Android jniLibs/*.so) for NBDZ delta updates
            implementation("com.github.luben:zstd-jni:${libs.versions.zstd.jni.get()}@aar")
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
            // The videos: JavaFX Media plays them with the system's decoders. Its jars hold the
            // natives of one platform each, this machine's here; the Windows app gets its own
            javaFxModules.forEach { implementation("org.openjfx:javafx-$it:${libs.versions.javafx.get()}:$javaFxPlatform") { isTransitive = false } }
            // ONNX Runtime for opt-in local EmbeddingGemma 2 semantic & multimodal search on Desktop
            implementation(libs.onnxruntime)
            // Apache PDFBox for in-app PDF rendering on Desktop
            implementation(libs.apache.pdfbox)
            // Zstandard JNI bindings for NBDZ delta updates
            implementation(libs.zstd.jni)
        }

        desktopTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }

    }
}

// Each test class in a JVM of its own: what a class leaves behind, like the uncaught coroutine
// exceptions kotlinx-coroutines-test keeps for the next runTest, cannot fail or hide the next one.
// Cap at 6 parallel JVMs (half of CPU cores, overridable via -PtestForks=N) so Skia/Swing UI tests
// stay responsive while multi-class runs finish noticeably faster.
tasks.named<Test>("desktopTest") {
    maxParallelForks = providers.gradleProperty("testForks").orNull?.toIntOrNull()?.coerceAtLeast(1)
        ?: (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 6)
    forkEvery = 1
    // A test that builds the app's real graph must never reach the owner's Drive with the sign-in
    // kept in his keychain (di/AppModules.desktop.kt)
    systemProperty("noteelus.drive", "off")
    // Nor check GitHub for updates while tests run
    systemProperty("noteelus.update", "off")
    // Nor upload crash events while tests run
    systemProperty("noteelus.crashReporting", "off")
    // Nor start the local MCP HTTP server while tests run
    systemProperty("noteelus.mcp", "off")
    // Nor start local semantic background indexing while tests run
    systemProperty("noteelus.semantic", "off")
    // Expose generated app resources (including install/Noteelus.apk.bin when built) to desktop tests
    dependsOn("phoneApkResource")
    systemProperty(
        "compose.application.resources.dir",
        layout.buildDirectory.dir("generated/appResources/common").get().asFile.absolutePath,
    )
    // Nor the lock the owner may have set in it (data/lock/AppLock.kt)
    systemProperty("noteelus.lock", "memory")
    // Nor any item of his keychain: the api keys and the Drive sign-in stay in memory (di/AppModules.desktop.kt).
    // An app a test starts in a JVM of its own is given the three on its command line (AppQuitTest)
    systemProperty("noteelus.keystore", "memory")
    // The zip reader's fuzzing at its big count (-PzipFuzz=4000) and the timing of a 200 MB import
    // (-PzipTiming=200), both left out of the suite's own run (the check of K6)
    providers.gradleProperty("zipFuzz").orNull?.let { systemProperty("noteelus.zipFuzz", it) }
    providers.gradleProperty("zipTiming").orNull?.let { systemProperty("noteelus.zipTiming", it) }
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
    add("kspWasmJs", libs.room.compiler)
}

val runtimeModules = rootProject.file("tools/installer/runtime-modules.txt").readLines()
    .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

// The self-test of the desktop app (Noteelus --self-test) compares its Java runtime with the list
// the installers read, and writes the reference note of Notee 1: both files go into the app as they
// are, so that neither is ever typed twice
val selfTestResources = tasks.register<Sync>("selfTestResources") {
    from(rootProject.files("tools/installer/runtime-modules.txt", "docs/notee1/final-reference-note.md")) {
        into("selftest")
    }
    into(layout.buildDirectory.dir("generated/selfTestResources"))
}
kotlin.sourceSets.getByName("desktopMain").resources.srcDir(selfTestResources)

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
            -framework CoreGraphics -framework CoreImage -framework QuartzCore \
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

// The desktop app carries the Android .apk as a standalone resource file under
// $APPDIR/resources/install/Noteelus.apk.bin (outside composeApp-desktop.jar) to hand to a phone
// (Réglages > Installer sur mon téléphone). Keeping it outside the JAR shrinks composeApp-desktop.jar,
// speeds up ProGuard/packaging, and lets NTD1 tree deltas copy or patch it independently.
// It is taken from the release build of androidApp, which this task does not run: when the .apk is
// not built, nothing is copied and the guide says so. tools/release.sh builds the .apk before any
// desktop installer.
val phoneApkName = "Noteelus.apk.bin"
val phoneApkResource = tasks.register<Sync>("phoneApkResource") {
    // The name is an input: a copy made under another name is not left in place
    inputs.property("name", phoneApkName)
    from(rootProject.layout.projectDirectory.file("androidApp/build/outputs/apk/release/androidApp-release.apk")) {
        rename { phoneApkName }
        into("install")
    }
    into(layout.buildDirectory.dir("generated/appResources/common"))
    doLast {
        destinationDir.mkdirs()
    }
}
tasks.matching { it.name.startsWith("prepareAppResources") }.configureEach {
    dependsOn(phoneApkResource)
}

compose.desktop {
    application {
        mainClass = "com.melanoxy.noteelus.MainKt"

        // The Java runtime's options, in Noteelus.cfg; tools/installer/build-windows.sh writes the
        // same in the Windows app's. Skiko asks for a full collection every 30 s while frames are
        // drawn (its FrameWatcher, to free the native memory of old pictures): a stop of 50 to 90 ms
        // in the middle of an animation, measured by Noteelus --perf-run (docs/perf). Asked so, the
        // collector frees the same memory in a concurrent cycle, which stops the app 1 or 2 ms
        jvmArgs += "-XX:+ExplicitGCInvokesConcurrent"

        // The released app is shrunk by ProGuard: the code no path reaches is left out. Names are
        // kept as they are, so an error report still reads like the source
        buildTypes.release.proguard {
            obfuscate.set(false)
            configurationFiles.from(project.file("proguard-desktop.pro"))
        }

        nativeDistributions {
            // The owner's choice of 3 November: a .pkg on the Mac. The Windows installer is made by
            // NSIS from the app folder (tools/installer/noteelus.nsi), not by jpackage
            targetFormats(TargetFormat.Pkg, TargetFormat.Deb)
            // The name the installed app goes by; its data folder is named apart, in appDataDirectory()
            packageName = "Noteelus"
            packageVersion = "1.0.276"
            // Only the Java modules the app needs go in the installer. The list is a file, shared
            // with the Windows build; a module missing from it only fails when the feature that
            // needs it is first used, so it says why each one is there
            modules(*runtimeModules.toTypedArray())
            appResourcesRootDir.set(layout.buildDirectory.dir("generated/appResources"))
            // Built on Windows, the app also reads the roots Windows trusts (data/services/SystemTrust.kt),
            // as tools/installer/build-windows.sh adds it: the module only exists in a Windows JDK
            if (System.getProperty("os.name").startsWith("Windows")) modules("jdk.crypto.mscapi")
            macOS {
                bundleID = "com.melanoxy.noteelus"
                // Made from branding/icon-macos.svg, the owner's hashtag
                iconFile.set(project.file("icons/noteelus.icns"))
            }
            windows {
                // Made from branding/Noteelus.icon (rounded squircle, tools/installer/make_ico.py)
                iconFile.set(project.file("icons/noteelus.ico"))
            }
        }
    }
}

// The Windows app's jars and native drawing library, gathered on the Mac for
// tools/installer/build-windows.sh. The jars are the release's, shrunk by ProGuard, without the
// drawing library (skiko) built for this machine; the one built for Windows is unpacked beside
// them, as Compose's own packaging does on Windows.
val windowsSkiko by configurations.creating { isTransitive = false }
windowsSkiko.dependencies.addLater(provider {
    val skiko = configurations["desktopRuntimeClasspath"].incoming.resolutionResult.allComponents
        .mapNotNull { it.moduleVersion }
        .first { it.group == "org.jetbrains.skiko" && it.name == "skiko-awt" }
    dependencies.create("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:${skiko.version}")
})

// An Intel Mac. androidx.sqlite's bundled driver stopped shipping its Intel Mac library with 2.7.0
// (« Cannot find a suitable SQLite binary for mac os x | x86_64 »): the one of 2.6.2, the last that
// has it, is put where the driver looks for it. It registers the same native methods as the
// library of the version in use; the self-test of the Intel build opens a database with it.
// Only when the build itself runs on an Intel Java (tools/release.sh mac with NOTEELUS_JDK)
val macIntelSqlite by configurations.creating { isTransitive = false }
dependencies { macIntelSqlite("androidx.sqlite:sqlite-bundled-jvm:2.6.2") }
val macIntelSqliteNative by tasks.registering(Sync::class) {
    from({ zipTree(macIntelSqlite.singleFile) }) { include("natives/osx_x64/**") }
    into(layout.buildDirectory.dir("mac-intel/sqlite"))
}
if (System.getProperty("os.name").lowercase().contains("mac") && System.getProperty("os.arch") !in setOf("aarch64", "arm64")) {
    kotlin.sourceSets.getByName("desktopMain").resources.srcDir(macIntelSqliteNative)
}

// Cross-packaging the Intel Mac installer from a native Apple silicon build: reuses the exact
// ProGuard-shrunk bytecode jars, swapping only skiko-awt-runtime, javafx, and the Intel SQLite JNI.
val macIntelSkiko by configurations.creating { isTransitive = false }
macIntelSkiko.dependencies.addLater(provider {
    val skiko = configurations["desktopRuntimeClasspath"].incoming.resolutionResult.allComponents
        .mapNotNull { it.moduleVersion }
        .first { it.group == "org.jetbrains.skiko" && it.name == "skiko-awt" }
    dependencies.create("org.jetbrains.skiko:skiko-awt-runtime-macos-x64:${skiko.version}")
})

val macIntelJavaFx by configurations.creating { isTransitive = false }
dependencies {
    javaFxModules.forEach { macIntelJavaFx("org.openjfx:javafx-$it:${libs.versions.javafx.get()}:mac") }
}

val macIntelSqliteJar by tasks.registering(Zip::class) {
    dependsOn(macIntelSqliteNative)
    from(layout.buildDirectory.dir("mac-intel/sqlite"))
    archiveFileName.set("mac-intel-sqlite-native.jar")
    destinationDirectory.set(layout.buildDirectory.dir("mac-intel/sqlite-jar"))
}

tasks.register<Sync>("macIntelAppJars") {
    dependsOn("proguardReleaseJars", macIntelSqliteJar)
    from(layout.buildDirectory.dir("compose/tmp/main-release/proguard")) {
        include("*.jar")
        exclude("skiko-awt-runtime-*", "javafx-*")
    }
    from(macIntelJavaFx)
    from(macIntelSkiko)
    from(macIntelSqliteJar.flatMap { it.archiveFile })
    into(layout.buildDirectory.dir("mac-intel/jars"))
}

tasks.register<Sync>("macIntelSkikoNatives") {
    from({ macIntelSkiko.map { zipTree(it) } }) {
        include("libskiko-macos-x64.dylib", "libskiko-macos-x64.dylib.sha256")
    }
    into(layout.buildDirectory.dir("mac-intel/natives"))
}

// JavaFX's jars of Windows hold its natives and its own Windows classes: they replace the ones of
// this machine as they are, not shrunk, as ProGuard keeps every JavaFX class anyway
val windowsJavaFx by configurations.creating { isTransitive = false }
dependencies {
    javaFxModules.forEach { windowsJavaFx("org.openjfx:javafx-$it:${libs.versions.javafx.get()}:win") }
}

tasks.register<Sync>("windowsAppJars") {
    dependsOn("proguardReleaseJars")
    from(layout.buildDirectory.dir("compose/tmp/main-release/proguard")) {
        include("*.jar")
        exclude("skiko-awt-runtime-*", "javafx-*")
    }
    from(windowsJavaFx)
    into(layout.buildDirectory.dir("windows/jars"))
}

tasks.register<Sync>("windowsSkikoNatives") {
    from({ windowsSkiko.map { zipTree(it) } }) {
        include("skiko-windows-x64.dll", "skiko-windows-x64.dll.sha256", "icudtl.dat")
    }
    into(layout.buildDirectory.dir("windows/natives"))
}

// Cross-packaging the Linux x86_64 AppImage on macOS: mirrors the Windows setup by reusing the
// ProGuard-shrunk bytecode jars and swapping only skiko-awt-runtime and JavaFX for Linux x64.
val linuxSkiko by configurations.creating { isTransitive = false }
linuxSkiko.dependencies.addLater(provider {
    val skiko = configurations["desktopRuntimeClasspath"].incoming.resolutionResult.allComponents
        .mapNotNull { it.moduleVersion }
        .first { it.group == "org.jetbrains.skiko" && it.name == "skiko-awt" }
    dependencies.create("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:${skiko.version}")
})

val linuxJavaFx by configurations.creating { isTransitive = false }
dependencies {
    javaFxModules.forEach { linuxJavaFx("org.openjfx:javafx-$it:${libs.versions.javafx.get()}:linux") }
}

tasks.register<Sync>("linuxAppJars") {
    dependsOn("proguardReleaseJars")
    from(layout.buildDirectory.dir("compose/tmp/main-release/proguard")) {
        include("*.jar")
        exclude("skiko-awt-runtime-*", "javafx-*")
    }
    from(linuxJavaFx)
    into(layout.buildDirectory.dir("linux-x64/jars"))
}

tasks.register<Sync>("linuxSkikoNatives") {
    from({ linuxSkiko.map { zipTree(it) } }) {
        include("*.so", "*.so.sha256", "icudtl.dat")
    }
    into(layout.buildDirectory.dir("linux-x64/natives"))
}

// Compose 1.12.2 cannot start ProGuard under Gradle 9.7: after it has written ProGuard's
// configuration, its runner reads an output stream that Gradle no longer gives
// ("getStandardOutput(...) must not be null"). While running ProGuard directly from that
// configuration, we also pass through already-100%-kept native/third-party jars as -libraryjars
// (copied untouched to the output folder) so ProGuard spends time only on shrinkable bytecode.
abstract class ProcessRunner @javax.inject.Inject constructor(val exec: org.gradle.process.ExecOperations)

tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractProguardTask>().configureEach {
    val pluginActions = actions.toList()
    val runner = project.objects.newInstance<ProcessRunner>()
    val tmpDir = layout.buildDirectory.dir("compose/tmp/$name")
    val rootConfiguration = tmpDir.map { it.file("root-config.pro") }
    val jarsConfiguration = tmpDir.map { it.file("jars-config.pro") }
    val fastRootConfiguration = tmpDir.map { it.file("fast-root-config.pro") }
    val fastJarsConfiguration = tmpDir.map { it.file("fast-jars-config.pro") }
    val proguardJars = proguardFiles
    val heap = maxHeapSize
    val parallelRunner = rootProject.layout.projectDirectory.file("tools/installer/ParallelProGuard.java").asFile
    val javaBin = org.gradle.internal.jvm.Jvm.current().javaExecutable.absolutePath
    val passthroughPrefixes = listOf(
        "onnxruntime-",
        "skiko-awt-runtime-",
        "zstd-jni-",
        "javafx-",
        "pdfbox-",
        "fontbox-",
        "jna-",
    )
    actions.clear()
    doLast {
        var configToRun = rootConfiguration.get().asFile
        try {
            pluginActions.forEach { it.execute(this) }
        } catch (failure: Exception) {
            val isThePluginBug = generateSequence<Throwable>(failure) { it.cause }
                .any { it.message?.contains("getStandardOutput") == true }
            if (!isThePluginBug) throw failure
            val rawJars = jarsConfiguration.get().asFile
            val rawRoot = rootConfiguration.get().asFile
            if (rawJars.isFile && rawRoot.isFile) {
                val lines = rawJars.readLines()
                val outLines = ArrayList<String>(lines.size)
                val inRe = Regex("""^-injars\s+'([^']+)'(.*)$""")
                val outRe = Regex("""^-outjars\s+'([^']+)'(.*)$""")
                var idx = 0
                while (idx < lines.size) {
                    val inMatch = inRe.matchEntire(lines[idx])
                    val outMatch = if (inMatch != null && idx + 1 < lines.size) outRe.matchEntire(lines[idx + 1]) else null
                    if (inMatch != null && outMatch != null) {
                        val inPath = inMatch.groupValues[1]
                        val outPath = outMatch.groupValues[1]
                        val inFile = file(inPath)
                        val outFile = file(outPath)
                        val isPassthrough = passthroughPrefixes.any { inFile.name.startsWith(it) }
                        if (isPassthrough && inFile.isFile) {
                            outFile.parentFile?.mkdirs()
                            inFile.copyTo(outFile, overwrite = true)
                            outLines += "-libraryjars '$inPath'"
                            idx += 2
                            continue
                        }
                    }
                    outLines += lines[idx]
                    idx += 1
                }
                val fastJars = fastJarsConfiguration.get().asFile
                fastJars.writeText(outLines.joinToString("\n") + "\n")
                val fastRoot = fastRootConfiguration.get().asFile
                fastRoot.writeText(rawRoot.readText().replace(rawJars.absolutePath, fastJars.absolutePath))
                configToRun = fastRoot
            }
            val effectiveHeap = heap.orNull ?: "6g"
            if (parallelRunner.isFile) {
                runner.exec.exec {
                    commandLine(
                        javaBin,
                        "-Xmx$effectiveHeap",
                        "-cp",
                        proguardJars.asPath,
                        parallelRunner.absolutePath,
                        "@${configToRun.absolutePath}",
                    )
                }
            } else {
                runner.exec.javaexec {
                    classpath(proguardJars)
                    mainClass.set("proguard.ProGuard")
                    maxHeapSize = effectiveHeap
                    args("@${configToRun.absolutePath}")
                }
            }
        }
    }
}
