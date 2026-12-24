package com.melanoxy.noteelus.app.guards

import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Names that live outside the code, and that moving a class to another package must not break.
 *
 * Three kinds of text hold a name that starts with the app's own, "com.melanoxy.noteelus":
 * - a name something else remembers: Android keeps the autofill service the owner chose and the
 *   background workers it has scheduled, a phone's home screen keeps the activity it opens, an AI
 *   client keeps the class it starts. Those classes stay where they are, for good ([pinned]);
 * - a label that only looks like a package: the service an entry of the keychain is filed under,
 *   an extra of an Android intent. Changing one would lose the owner's sign-in or lock ([labels]);
 * - the name of a class written as text, which the compiler does not check: the Android manifest,
 *   the rules that tell ProGuard and R8 what to keep, the build scripts. Each must still name a
 *   class or a package that exists.
 */
class StoredNamesTest {

    private val name = Regex("""com\.melanoxy\.noteelus(?:\.[A-Za-z_][\w$-]*)+""")

    /** Classes other programs start or remember by name: each is declared in exactly this package */
    private val pinned = listOf(
        "com.melanoxy.noteelus.MainKt",
        "com.melanoxy.noteelus.MainActivity",
        "com.melanoxy.noteelus.MainApplication",
        "com.melanoxy.noteelus.data.drive.DriveSignInActivity",
        "com.melanoxy.noteelus.data.drive.DriveSyncWorker",
        "com.melanoxy.noteelus.data.agenda.AgendaReminderWorker",
        "com.melanoxy.noteelus.data.keychain.autofill.AutofillAuthActivity",
        "com.melanoxy.noteelus.data.keychain.autofill.NoteelusAutofillService",
    )

    /** Labels that are not classes. The list is whole: a label added or changed has to be written here */
    private val labels = setOf(
        // Entries of the keychain, the lock and the sign-ins
        "com.melanoxy.noteelus.keys",
        "com.melanoxy.noteelus.lock",
        "com.melanoxy.noteelus.drive",
        "com.melanoxy.noteelus.calendar",
        "com.melanoxy.noteelus.mcp",
        "com.melanoxy.noteelus.vault.biometric",
        "com.melanoxy.noteelus.self-test",
        // What the system files under the app's name
        "com.melanoxy.noteelus.agenda",
        "com.melanoxy.noteelus.autostart",
        "com.melanoxy.noteelus.appdata.xml",
        "com.melanoxy.noteelus.Noteelus",
        // The package the build gives the generated resources class, which is in no source file
        "com.melanoxy.noteelus.core.resources",
        // Extras of Android intents
        "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_CALENDAR_ID",
        "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_DATE",
        "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_EVENT_ID",
        "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_SUBTASK_ID",
        "com.melanoxy.noteelus.EXTRA_AGENDA_REMINDER_TASK_UUID",
        "com.melanoxy.noteelus.HANDLED_AGENDA_REMINDER",
        "com.melanoxy.noteelus.HANDLED_EXTERNAL_OPEN",
        // Queues of the Mac's capture library
        "com.melanoxy.noteelus.capture",
        "com.melanoxy.noteelus.capture.camera",
        "com.melanoxy.noteelus.capture.mic",
        "com.melanoxy.noteelus.capture.ocr",
        "com.melanoxy.noteelus.capture.write",
    )

    /** Every Kotlin and Java file of every module, tests included: a script may name a test */
    private val sources: List<File> by lazy {
        RepoPaths.modules.flatMap { module ->
            File(module, "src").walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
        }
    }

    /**
     * For each package, the names its files declare (classes, functions, values) and the class
     * Kotlin makes of each file ("MainKt"). A name declared inside a class counts too: the check is
     * that a text does not name something that is nowhere, not that it compiles.
     */
    private val declared: Map<String, Set<String>> by lazy {
        val packageLine = Regex("""^package\s+([\w.]+)""", RegexOption.MULTILINE)
        val declaration = Regex(
            """\b(?:class|object|interface|typealias)\s+([A-Za-z_]\w*)""" +
                """|\bfun\s+(?:<[^>]+>\s*)?(?:[\w<>?,. ]*\.)?([A-Za-z_]\w*)\s*\(""" +
                """|\bva[lr]\s+(?:[\w<>?,. ]*\.)?([A-Za-z_]\w*)""",
        )
        sources.mapNotNull { file ->
            val text = file.readText()
            val pack = packageLine.find(text)?.groupValues?.get(1) ?: return@mapNotNull null
            val fileClass = file.name.substringBeforeLast('.').replace('.', '_').replaceFirstChar { it.uppercase() } + "Kt"
            pack to (declaration.findAll(text).flatMap { it.groupValues.drop(1) }.filter { it.isNotEmpty() }.toSet() + fileClass)
        }.groupBy({ it.first }, { it.second }).mapValues { (_, sets) -> sets.flatten().toSet() }
    }

    /** True when the text names a package, a parent of one, or something declared in a package */
    private fun exists(named: String): Boolean {
        val packages = declared.keys
        if (packages.any { it == named || it.startsWith("$named.") }) return true
        val pack = packages.filter { named.startsWith("$it.") }.maxByOrNull { it.length } ?: return false
        val first = named.removePrefix("$pack.").substringBefore('.').substringBefore('$')
        return first in declared.getValue(pack)
    }

    /** The text of the string literals of a Kotlin file: what the compiler takes as it is */
    private fun literalsOf(code: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < code.length) {
            when {
                code.startsWith("//", i) -> i = code.indexOf('\n', i).let { if (it < 0) code.length else it }
                code.startsWith("/*", i) -> i = code.indexOf("*/", i + 2).let { if (it < 0) code.length else it + 2 }
                code.startsWith("\"\"\"", i) -> {
                    val end = code.indexOf("\"\"\"", i + 3).let { if (it < 0) code.length else it }
                    out.append(code, i + 3, end).append('\n')
                    i = end + 3
                }
                code[i] == '"' -> {
                    var j = i + 1
                    while (j < code.length && code[j] != '"' && code[j] != '\n') j += if (code[j] == '\\') 2 else 1
                    out.append(code, i + 1, minOf(j, code.length)).append('\n')
                    i = j + 1
                }
                code[i] == '\'' -> i = code.indexOf('\'', i + if (code.getOrNull(i + 1) == '\\') 3 else 2).let { if (it < 0) code.length else it + 1 }
                else -> i++
            }
        }
        return out.toString()
    }

    /** The files, other than Kotlin code, where a class is named as text */
    private fun textFiles(): List<File> {
        val kinds = setOf("xml", "pro", "kts", "sh", "ps1", "py", "nsi", "txt", "java", "m", "swift", "plist", "xcconfig", "pbxproj", "toml", "properties")
        val skipped = setOf("build", "cache", "node_modules", "__pycache__", "modularize", "kotlin", "composeResources", "Pods")
        val roots = RepoPaths.modules.map { File(it, "src") } + listOf("tools", "iosApp", "build-logic", "gradle").map(RepoPaths::file)
        val walked = roots.filter { it.isDirectory }.flatMap { root ->
            root.walkTopDown().onEnter { it.name !in skipped && !it.name.startsWith(".") }.filter { it.isFile && it.extension in kinds && it.length() < 2_000_000 }
        }
        // A module's own build file and its ProGuard rules, and the root's
        val tops = (RepoPaths.modules + RepoPaths.root).flatMap { it.listFiles { file -> file.isFile && file.extension in kinds }.orEmpty().toList() }
        return (walked + tops).distinct().filter { it.name != "local.properties" }
    }

    private fun path(file: File) = file.relativeTo(RepoPaths.root).path

    /** Each name written as text, with the files that write it */
    private val written: Map<String, List<String>> by lazy {
        val inText = textFiles().flatMap { file -> name.findAll(file.readText()).map { it.value to path(file) } }
        val inCode = RepoPaths.mainKotlinFiles().flatMap { file -> name.findAll(literalsOf(file.readText())).map { it.value to path(file) } }
        (inText + inCode).groupBy({ it.first }, { it.second }).mapValues { it.value.distinct() }
    }

    @Test
    fun theClassesOtherProgramsRememberAreWhereTheyWere() {
        val moved = pinned.filterNot { full ->
            full.substringAfterLast('.') in declared[full.substringBeforeLast('.')].orEmpty()
        }
        assertEquals(emptyList(), moved, "Android, a home screen or an AI client knows these classes by this exact name")
    }

    @Test
    fun theLabelsOfTheKeychainAndOfTheSystemAreTheSame() {
        assertEquals(emptySet(), labels - written.keys, "labels the app no longer writes: what was filed under them is lost")
        // Whatever else is written as text has to be the name of a class or of a package
        val strangers = (written.keys - labels).filterNot(::exists)
        assertEquals(emptyList(), strangers, "neither a known label nor a class that exists: " + strangers.associateWith { written[it] })
    }

    @Test
    fun theScanReadsTheFilesThatNameClasses() {
        val read = written.values.flatten().toSet()
        val expected = listOf("androidApp/src/main/AndroidManifest.xml", "androidApp/proguard-rules.pro", "composeApp/proguard-desktop.pro", "composeApp/build.gradle.kts")
        assertEquals(emptyList(), expected.filterNot { it in read }, "files the scan should have found names in")
        // And it tells a class from a label: the service the owner chose in Android's settings is a class
        assertEquals(true, exists("com.melanoxy.noteelus.data.keychain.autofill.NoteelusAutofillService"))
        assertEquals(true, exists("com.melanoxy.noteelus.data.keychain.**".removeSuffix(".**")))
        assertEquals(false, exists("com.melanoxy.noteelus.data.keychain.autofill.NoSuchService"))
        assertEquals(false, exists("com.melanoxy.noteelus.keys"))
    }
}
