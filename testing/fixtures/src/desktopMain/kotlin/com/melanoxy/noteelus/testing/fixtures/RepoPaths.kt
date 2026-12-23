package com.melanoxy.noteelus.testing.fixtures

import java.io.File

/**
 * Where the repository's files are, for the tests that read them: the docs, a tool's script, the
 * sources themselves. A test runs in the folder of its Gradle module, and both the test and the
 * file it reads may change module, so a file is asked for from the repository's root, or by what
 * it is (a source file, a shared resource), never from the folder the test happens to run in.
 */
object RepoPaths {
    /** The repository's root: the first folder, going up from where the test runs, that holds the Gradle wrapper */
    val root: File by lazy {
        generateSequence(File(".").canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").isFile && File(it, "gradlew").isFile }
            ?: error("No repository root above ${File(".").canonicalPath}")
    }

    /** A file or a folder by its path from the root: file("docs/notee1/conformance-v1.txt") */
    fun file(path: String): File = File(root, path)

    /** The folder of every Gradle module, as settings.gradle.kts lists them */
    val modules: List<File> by lazy {
        val included = Regex("""include\(([^)]*)\)""").findAll(file("settings.gradle.kts").readText()).joinToString { it.groupValues[1] }
        Regex("\"(:[\\w:-]+)\"").findAll(included).map { file(it.groupValues[1].removePrefix(":").replace(':', '/')) }.toList()
    }

    /**
     * A file by its path inside a module, in whichever module has it:
     * inModule("src/desktopTest/resources/videos/portrait.mp4"). When no module has it, the file
     * returned does not exist and its path says so.
     */
    fun inModule(path: String): File =
        modules.map { File(it, path) }.firstOrNull { it.exists() } ?: file("no module has/$path")

    /** A resource the app ships (a string table, a font, a demo note): composeResource("files/demo") */
    fun composeResource(path: String): File = inModule("src/commonMain/composeResources/$path")

    /** The Kotlin files of the given source sets, in every module: kotlinFiles("commonMain", "androidMain") */
    fun kotlinFiles(vararg sourceSets: String): List<File> =
        modules.flatMap { module -> sourceSets.map { File(module, "src/$it/kotlin") } }
            .flatMap { folder -> folder.walkTopDown().filter { it.isFile && it.extension == "kt" } }

    /**
     * Every Kotlin file the app is made of: the main source sets of every module. The tests are
     * left out, and so is what only the tests use: the fakes and fixtures of the testing modules
     */
    fun mainKotlinFiles(): List<File> =
        modules.filterNot { it.parentFile.name == "testing" }.flatMap { module -> File(module, "src").listFiles { set -> set.isDirectory && set.name.endsWith("Main", ignoreCase = true) }.orEmpty().toList() }
            .flatMap { set -> set.walkTopDown().filter { it.isFile && it.extension == "kt" } }

    /** The one source file of that name, in whichever module and source set holds it: source("ContainerCipher.kt") */
    fun source(name: String): File {
        val found = modules.flatMap { module -> File(module, "src").walkTopDown().filter { it.isFile && it.name == name } }
        return found.singleOrNull() ?: error("${found.size} source files are named $name: ${found.map { it.relativeTo(root).path }}")
    }
}
