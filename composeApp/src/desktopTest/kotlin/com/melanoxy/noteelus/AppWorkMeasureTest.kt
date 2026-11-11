@file:OptIn(InternalComposeTracingApi::class)

package com.melanoxy.noteelus

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.notee.noteeParseProbe
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneBlockProbe
import com.melanoxy.noteelus.ui.screens.composition.PaneBlockProbe
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.awt.AWTEvent
import java.awt.EventQueue
import java.awt.Toolkit
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

private const val WAIT = 15_000L

// How much work the app does for what the owner does most, on a long note that holds every kind of
// block: how many times the note is read, how many blocks of the pane are composed, measured and
// drawn again, how much runs on the main thread, and how long it takes. The frames are drawn by the
// test alone, so that the counts are the same on a busy machine. It asserts counts, never times:
// the times are printed, to read on a quiet machine
class AppWorkMeasureTest {

    private val folder = Files.createTempDirectory("measure").toFile()
    private val app = EditorTestApp().apply { fileStorageManager.folder = folder.path }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val password = "pain-et-lait"

    // ---- WHAT IS COUNTED ----

    private val compositions = ConcurrentHashMap<String, AtomicInteger>()
    // The same by the file of the app they are in, the libraries' own left out
    private val compositionsByFile = ConcurrentHashMap<String, AtomicInteger>()
    private val parses = AtomicInteger()
    private val parsesOnTheMainThread = AtomicInteger()
    private val measured = AtomicInteger()
    private val measuredKeys: MutableSet<String> = ConcurrentHashMap.newKeySet()
    // Who read the whole note, for the report: the first function of the app above the parser
    private val parseCallers = ConcurrentHashMap<String, AtomicInteger>()
    private val drawn = AtomicInteger()
    private val mainThreadNanos = AtomicLong()
    private val mainThreadEvents = AtomicInteger()

    // Every composable function that runs, by name: one that is skipped is not told
    private val tracer = object : CompositionTracer {
        override fun isTraceInProgress() = true
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            compositions.getOrPut(info.substringBefore(" (")) { AtomicInteger() }.incrementAndGet()
            if (info.startsWith("com.melanoxy")) {
                compositionsByFile.getOrPut(info.substringAfter(" (", "").substringBefore(":")) { AtomicInteger() }.incrementAndGet()
            }
        }
        override fun traceEventEnd() {}
    }

    private val blockProbe = object : PaneBlockProbe {
        override fun measured(key: String) { measured.incrementAndGet(); measuredKeys += key }
        override fun drawn(key: String) { drawn.incrementAndGet() }
    }

    // Times each event of the main thread: the keys, the frames and the coroutines of Dispatchers.Main
    private class TimedQueue(val nanos: AtomicLong, val events: AtomicInteger) : EventQueue() {
        override fun dispatchEvent(event: AWTEvent) {
            val start = System.nanoTime()
            try {
                super.dispatchEvent(event)
            } finally {
                nanos.addAndGet(System.nanoTime() - start)
                events.incrementAndGet()
            }
        }
        fun stop() = pop()
    }

    private val queue = TimedQueue(mainThreadNanos, mainThreadEvents)

    init {
        writePicture(File(folder, "plage.png"), 0xFF3B82F6.toInt())
        writePicture(File(folder, "phare.png"), 0xFFF59E0B.toInt())
        Composer.setTracer(tracer)
        noteeParseProbe = {
            parses.incrementAndGet()
            val isMain = SwingUtilities.isEventDispatchThread()
            if (isMain) parsesOnTheMainThread.incrementAndGet()
            val caller = Throwable().stackTrace.drop(1).firstOrNull { frame ->
                frame.className.startsWith("com.melanoxy") && !frame.className.contains("NoteeBlockParser") && !frame.className.contains("AppWorkMeasureTest")
            }?.let { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}${if (isMain) " (main)" else ""}" } ?: "?"
            parseCallers.getOrPut(caller) { AtomicInteger() }.incrementAndGet()
        }
        Toolkit.getDefaultToolkit().systemEventQueue.push(queue)
    }

    @AfterTest
    fun close() {
        SwingUtilities.invokeAndWait { queue.stop() }
        noteeParseProbe = null
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = false
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
            override fun traceEventEnd() {}
        })
        scope.cancel()
        app.close()
        folder.deleteRecursively()
    }

    // What one step cost
    data class Work(
        val parses: Int, val parsesOnTheMainThread: Int, val composables: Int, val blocksComposed: Int,
        val blocksMeasured: Int, val distinctBlocksMeasured: Int, val blocksDrawn: Int, val mainThreadMillis: Long, val mainThreadEvents: Int, val millis: Long,
    )

    private fun composedCount() = compositions.values.sumOf { it.get() }
    private fun composedCount(name: String) = compositions[name]?.get() ?: 0

    private fun reset() {
        compositions.clear()
        parses.set(0); parsesOnTheMainThread.set(0); measured.set(0); drawn.set(0)
        measuredKeys.clear(); parseCallers.clear(); compositionsByFile.clear()
        mainThreadNanos.set(0); mainThreadEvents.set(0)
    }

    private suspend fun measure(step: suspend () -> Unit): Work {
        reset()
        val start = System.nanoTime()
        step()
        val millis = (System.nanoTime() - start) / 1_000_000
        return Work(
            parses = parses.get(), parsesOnTheMainThread = parsesOnTheMainThread.get(), composables = composedCount(),
            blocksComposed = composedCount(BLOCK), blocksMeasured = measured.get(), distinctBlocksMeasured = measuredKeys.size, blocksDrawn = drawn.get(),
            mainThreadMillis = mainThreadNanos.get() / 1_000_000, mainThreadEvents = mainThreadEvents.get(), millis = millis,
        )
    }

    // Frames until one composes nothing, as a window that has nothing more to show stops drawing:
    // two more frames after that, so that what a frame started has ended
    private suspend fun TestScene.frames(advanceMillis: Long = 16) {
        var quiet = 0
        var count = 0
        while (quiet < 2 && count < 200) {
            val before = composedCount()
            clockMillis += advanceMillis
            renderFrame()
            delay(5)
            if (composedCount() == before) quiet++ else quiet = 0
            count++
        }
    }

    // The pane shows the text the editor holds
    private suspend fun paneIsBuilt() = app.waitUntil("the pane shows the editor's text", WAIT) {
        app.compositionViewModel.compositionUiState.builtTextStateFlow.value?.text == app.editorText
    }

    private fun startsWith(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(label) } == true
    }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    // ---- THE STEPS ----

    @Test
    fun theWorkOfEachStepOfTheOwnersDay() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val note = richNote()
        val (projects, notes) = app.folder("Projets", "Semaine" to note, "Courses" to "# Courses\n\nDu lait, du pain.\n\n- [ ] Pommes\n- [ ] Riz")
        val rich = notes.first { it.content == note }
        val other = notes.first { it.content != note }
        val runs = 5
        val table = linkedMapOf<String, MutableList<Work>>()
        fun keep(name: String, work: Work) { table.getOrPut(name) { mutableListOf() } += work }
        val tops = linkedMapOf<String, List<String>>()

        TestScene {
            CompositionLocalProvider(LocalPaneBlockProbe provides blockProbe) {
                App(AppConfiguration(800.dp, 600.dp))
            }
        }.use { screen ->
            // A step measured: the frames drawn by the test alone, until nothing moves any more
            suspend fun step(name: String, block: suspend () -> Unit) {
                screen.isDrawnByTheTestOnly = true
                screen.frames(advanceMillis = 50)
                val work = measure(block)
                keep(name, work)
                tops.getOrPut(name) {
                    compositionsByFile.entries.sortedByDescending { it.value.get() }.take(12).map { "${it.value.get()} ${it.key}" } +
                        parseCallers.entries.sortedByDescending { it.value.get() }.map { "parse ${it.value.get()} ${it.key}" }
                }
                screen.isDrawnByTheTestOnly = false
            }
            // The pane back at its top, with the mouse wheel over it, as the user does it
            suspend fun paneToTheTop() {
                repeat(100) { screen.wheelAt(PANE_X, 300f, deltaY = -1f) }
                app.settle()
                screen.clockMillis += 5_000
                app.settle()
            }

            app.ui { app.clickNote(projects, rich) }
            app.waitForEditorText(note)
            paneIsBuilt()
            app.waitUntil("the pane shows the note", WAIT) { screen.texts.any { it.first == "Semaine chargée" } }
            app.settle()
            screen.clockMillis += 5_000
            app.settle()

            repeat(runs) { run ->
                // 40 letters typed in the editor, the pane beside it, each letter drawn before the next
                screen.requestFocus { node -> node.config.getOrNull(SemanticsProperties.EditableText)?.text?.startsWith("# Semaine") == true }
                app.settle()
                app.select(TextRange(app.editorText.indexOf("Lundi matin") + "Lundi matin".length))
                app.settle()
                step("editor: 40 keys") {
                    repeat(40) { index ->
                        val before = app.editorText.length
                        screen.typeText(if (index % 6 == 5) " " else "a")
                        app.waitUntil("the editor has the key", WAIT) { app.editorText.length == before + 1 }
                        paneIsBuilt()
                        screen.frames()
                    }
                }
                if (run == 0) File(SHOTS, "typed.png").writeBytes(screen.png())

                // 10 letters typed in a cell of a table of the pane
                paneToTheTop()
                // The table scrolls sideways, so the wheel brings it up, a turn at a time
                app.waitUntil("the table is in the middle of the pane", WAIT) {
                    val bounds = screen.fullBoundsOf(startsWith("Pâtes"))
                    val isThere = bounds != null && bounds.top > 100f && bounds.bottom < 500f
                    if (!isThere) {
                        screen.wheelAt(PANE_X, 300f, deltaY = 1f)
                        delay(100)
                    }
                    isThere
                }
                val cell = checkNotNull(screen.boundsOf(startsWith("Pâtes"))) { "no cell" }
                screen.clickAt(cell.center.x, cell.center.y)
                app.waitUntil("the cell has the focus, the focus is on ${screen.focusedFieldText?.take(20)}", WAIT) { screen.focusedFieldText?.startsWith("Pâtes") == true }
                app.settle()
                step("pane cell: 10 keys") {
                    repeat(10) {
                        val before = app.editorText.length
                        screen.typeText("e")
                        app.waitUntil("the note has the key", WAIT) { app.editorText.length == before + 1 }
                        paneIsBuilt()
                        screen.frames()
                    }
                }
                if (run == 0) File(SHOTS, "cell.png").writeBytes(screen.png())

                // The pane scrolled from its top to its bottom with the wheel, a frame each turn
                paneToTheTop()
                step("pane: wheel top to bottom") {
                    repeat(80) {
                        screen.wheelAt(PANE_X, 300f, deltaY = 1f)
                        screen.frames()
                    }
                }
                if (run == 0) File(SHOTS, "bottom.png").writeBytes(screen.png())

                // A block's menu opened with a right click, faded in, then closed with Esc
                paneToTheTop()
                val paragraph = checkNotNull(screen.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith("Une semaine dense") } == true ||
                        node.config.getOrNull(SemanticsProperties.EditableText)?.text?.startsWith("Une semaine dense") == true
                }) { "no paragraph" }
                step("menu: open and close") {
                    screen.rightClickAt(paragraph.left + 30, paragraph.top + 8)
                    screen.frames(advanceMillis = 50)
                    if (run == 0) File(SHOTS, "menu.png").writeBytes(screen.png())
                    screen.pressKey(Key.Escape)
                    screen.frames(advanceMillis = 50)
                }
                app.waitUntil("the menu is gone", WAIT) { screen.clockMillis += 100; screen.popupCount == 0 }

                // The explorer opened and closed, then the pane closed and opened
                // The menu button at the top of the left bar
                step("explorer: open and close") {
                    screen.clickAt(21f, 24f)
                    screen.frames(advanceMillis = 50)
                    if (run == 0) File(SHOTS, "explorer.png").writeBytes(screen.png())
                    screen.clickAt(21f, 24f)
                    screen.frames(advanceMillis = 50)
                }
                // The first light of the pane folds it, and the same again unfolds it
                step("pane: close and open") {
                    app.ui { app.noteeManager.toggleIsSecondScreenToFold() }
                    screen.frames(advanceMillis = 50)
                    if (run == 0) File(SHOTS, "no-pane.png").writeBytes(screen.png())
                    app.ui { app.noteeManager.toggleIsSecondScreenToFold() }
                    screen.frames(advanceMillis = 50)
                    paneIsBuilt()
                    screen.frames(advanceMillis = 50)
                }

                // To the other note and back
                step("notes: switch and back") {
                    app.ui { app.clickNote(projects, other) }
                    app.waitUntil("the other note is open", WAIT) { app.openNoteId == other.id }
                    paneIsBuilt()
                    screen.frames(advanceMillis = 50)
                    app.ui { app.clickNote(projects, rich) }
                    app.waitUntil("the rich note is open", WAIT) { app.openNoteId == rich.id }
                    paneIsBuilt()
                    screen.frames(advanceMillis = 50)
                }

                // The lock screen, and the note again
                if (run == 0) assertTrue(lock.setPassword(password, lockNow = false))
                step("lock: lock and open") {
                    app.ui { lock.onPadlock() }
                    app.waitUntil("locked", WAIT) { lock.state.value.isLocked }
                    screen.frames(advanceMillis = 50)
                    lock.unlock(password)
                    app.waitUntil("unlocked", WAIT) { !lock.state.value.isLocked }
                    paneIsBuilt()
                    screen.frames(advanceMillis = 50)
                }
                app.settle()
            }
        }

        // The counts of the first run, and the median time of all of them
        val lines = mutableListOf(
            "| step | parses | on main | composables | blocks composed | blocks measured (distinct) | blocks drawn | main thread ms | median ms |",
            "|---|---:|---:|---:|---:|---:|---:|---:|---:|",
        )
        table.forEach { (name, works) ->
            val w = works.first()
            val median = works.map { it.millis }.sorted()[works.size / 2]
            val mainMedian = works.map { it.mainThreadMillis }.sorted()[works.size / 2]
            lines += "| $name | ${w.parses} | ${w.parsesOnTheMainThread} | ${w.composables} | ${w.blocksComposed} | ${w.blocksMeasured} (${w.distinctBlocksMeasured}) | ${w.blocksDrawn} | $mainMedian | $median |"
        }
        val top = tops.entries.joinToString("\n\n") { (name, names) -> "$name:\n" + names.joinToString("\n") }
        println(lines.joinToString("\n"))
        File("build/app-work.md").writeText(lines.joinToString("\n") + "\n\nmost composed, first run:\n" + top + "\n\nall runs:\n" +
            table.entries.joinToString("\n") { (name, works) -> "$name: " + works.joinToString(" / ") { it.toString() } } + "\n")
    }

    private fun writePicture(file: File, colour: Int) {
        val image = BufferedImage(1600, 900, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 900) for (x in 0 until 1600) image.setRGB(x, y, if ((x / 100 + y / 100) % 2 == 0) colour else 0xFFFFFF)
        ImageIO.write(image, "png", file)
        app.fileStorageManager.files["${folder.path}/${file.name}"] = file.readBytes()
    }

    companion object {
        // Where the pane is, and where the pictures of the steps go, to look at
        private const val PANE_X = 650f
        private val SHOTS = File("build/app-work").apply { mkdirs() }
        private const val BLOCK = "com.melanoxy.noteelus.ui.screens.composition.NoteeCompositionItem"

        // A week of notes, as the owner writes them: about 300 lines that hold every kind of block
        fun richNote(): String {
            val days = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")
            val parts = mutableListOf(
                "# Semaine chargée",
                "",
                "Une semaine dense : **trois rendez-vous**, un marché, et :red[le dossier à rendre] avant vendredi. Les horaires sont sur [le site](https://example.com/horaires).",
                "",
                "::var[Budget (€)]{budget=80}",
                "::var[Courses faites ?]{fait=false}",
                "::var[Magasin]{magasin=marché options=marché,supérette}",
                "",
                "Table: courses",
                "| Article | Qté | Prix (€) | Total (€)   |",
                "|---------|----:|---------:|------------:|",
                "| Pâtes   | 2   | 1.20     | =qté * prix |",
                "| Café    | 1   | 6.50     | =qté * prix |",
                "| Fruits  | 3   | 2.10     | =qté * prix |",
                "| Riz     | 1   | 1.80     | =qté * prix |",
                "",
                "::var-hide{reste=\${budget - sum(courses.total)}}",
                "",
                "Sur \$budget €, il reste **\$reste €**, soit \${reste / 3} € par personne.",
                "",
            )
            days.forEachIndexed { index, day ->
                parts += listOf(
                    "## $day",
                    "",
                    "$day matin, un *café* et la revue des mails. Puis le point d'équipe, où l'on parle du planning et des congés de chacun.",
                    "",
                    "- [x] Relire le compte rendu de $day",
                    "- [ ] Appeler le garage",
                    "- [ ] Répondre à Claire",
                    "  - avec les dates",
                    "  - et le devis",
                    "",
                    "1. Préparer la salle",
                    "2. Imprimer l'ordre du jour",
                    "3. Envoyer le lien",
                    "",
                    "> Ne jamais promettre une date sans la noter.",
                    "",
                    "L'après-midi est plus calme : ~~réunion~~ annulée, du temps pour **écrire** et pour :hl[ranger le bureau].",
                    "",
                    "### Le soir",
                    "",
                    "Le soir de $day, le dîner, un peu de lecture et la liste du lendemain. Rien de pressé, mais tout est noté pour ne rien oublier.",
                    "",
                    "- Sortir les poubelles",
                    "- Arroser les plantes",
                    "- Charger le téléphone",
                    "",
                    "Une idée pour plus tard : ranger les photos de l'été par mois, et en garder une par jour.",
                    "",
                    "---",
                    "",
                )
                when (index) {
                    1 -> parts += listOf(
                        "Table: sorties",
                        "| Sortie    | Prix  |",
                        "|-----------|------:|",
                        "| Cinéma    | 9,50  |",
                        "| Musée     | 12    |",
                        "| Concert   |       |",
                        "| **Total** | =sum(sorties.prix) |",
                        "",
                        "```graph-bar Dépenses (€)",
                        "x: courses.article",
                        "y: courses.total",
                        "```",
                        "",
                    )
                    2 -> parts += listOf(
                        "![La plage](plage.png) ![Le phare](phare.png)",
                        "",
                        "> [!tip]",
                        "> Prendre les sacs : il en faut \${ceil(count(courses.article) / 2)}.",
                        "",
                    )
                    3 -> parts += listOf(
                        "```api meteo",
                        "GET https://api.open-meteo.com/v1/forecast?latitude=45.78&longitude=3.08&current=temperature_2m",
                        "```",
                        "",
                        "```graph-line Températures (°C)",
                        "x: [8, 12, 16, 20]",
                        "y: [10, 14, 12, 9]",
                        "```",
                        "",
                    )
                    4 -> parts += listOf(
                        "Table: heures",
                        "| Jour | Heures | Tarif | Montant |",
                        "|------|-------:|------:|--------:|",
                        "| Lun  | 7      | 40    | =heures * tarif |",
                        "| Mar  | 8      | 40    | =heures * tarif |",
                        "| Mer  | 6      | 40    | =heures * tarif |",
                        "",
                        "```kotlin",
                        "fun total(qte: Int, prix: Double) = qte * prix",
                        "```",
                        "",
                        ":::details[Notes de la réunion]",
                        "",
                        "Le budget est validé, la date reste à fixer.",
                        "",
                        ":::",
                        "",
                    )
                }
            }
            parts += listOf("## Fin de semaine", "", "Le dossier est rendu, et le week-end commence.")
            return parts.joinToString("\n")
        }
    }
}
