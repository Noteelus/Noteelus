import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// What every Noteelus module has in common: the five targets, the tree of source sets, the
// compiler's options and the way the desktop tests run. A module's own build file adds only what
// is its own: its dependencies, and for the app its packaging.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    // In every module, used or not: without it a @Serializable class still compiles, and only
    // fails when the app reads or writes it. A file that moves down can then never lose it
    id("org.jetbrains.kotlin.plugin.serialization")
    // In every module too, one that draws or not: the Compose compiler writes on each class whether
    // a screen may skip redrawing when it gets an equal one. A class compiled without it is taken
    // as unstable by the screens of the other modules, which then redraw more than they did
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = moduleNamespace
        compileSdk = catalog.ver("android-compileSdk").toInt()
        minSdk = catalog.ver("android-minSdk").toInt()
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
            freeCompilerArgs.add("-Xbackend-threads=0")
        }
    }

    iosArm64()
    iosSimulatorArm64()

    jvm("desktop") {
        compilerOptions {
            freeCompilerArgs.add("-Xbackend-threads=0")
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate()

    sourceSets {
        // What Android, iOS and the desktop share and the browser does not have
        val nonWebMain = create("nonWebMain") {
            dependsOn(commonMain.get())
        }
        getByName("desktopMain").dependsOn(nonWebMain)
        androidMain.get().dependsOn(nonWebMain)
        iosMain.get().dependsOn(nonWebMain)

        commonMain.dependencies {
            // What the Compose compiler's marks on the classes refer to
            implementation(catalog.lib("compose-runtime"))
        }
        getByName("desktopTest").dependencies {
            implementation(catalog.lib("kotlin-test"))
            implementation(catalog.lib("kotlinx-coroutines-test"))
        }
    }
}

// Two modules may end with the same word (":data:agenda", ":feature:agenda"): their jars are named
// after the whole path, so that none replaces another in the packaged app
tasks.withType<Jar>().configureEach {
    archiveBaseName.set(moduleArchiveName)
}

// A file's package is its folder, and starts with its module's package: checked with the tests
val verifyModulePackages = tasks.register<VerifyModulePackages>("verifyModulePackages") {
    group = "verification"
    description = "Checks that each Kotlin file's package is its folder and starts with the module's package"
    sources.from(fileTree("src") { include("*/kotlin/**/*.kt") })
    sourceFolder.set(layout.projectDirectory.dir("src"))
    modulePackage.convention(moduleNamespace)
    keptPackages.convention(emptyList())
    report.set(layout.buildDirectory.file("reports/modulePackages.txt"))
}
tasks.named("check") { dependsOn(verifyModulePackages) }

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
