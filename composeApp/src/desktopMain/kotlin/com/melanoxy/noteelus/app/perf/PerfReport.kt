package com.melanoxy.noteelus.app.perf

import java.io.File
import java.util.Locale

// The report of a perf run: one line per step, what the long frames of each step spent their time
// on, and the machine. Beside the Markdown, the numbers alone (.tsv), from which summary.md is
// written again with the median of every run in the folder
internal class PerfReport(
    private val run: PerfRun,
    private val recorded: PerfLog.Recorded,
    private val watchdog: Watchdog,
    private val windows: List<PerfSession.StepWindow>,
    private val failures: Map<String, String>,
    private val start: StartTimes,
    private val environment: List<Pair<String, String>>,
    private val refreshMillis: Double,
) {

    fun write(file: File) {
        file.parentFile?.mkdirs()
        // An animation's own frames, apart from the tail of a spring that no eye sees move: the
        // first half second after the gesture of each step that opens, closes or changes a panel
        val rows = windows.groupBy { it.name }.flatMap { (name, ofTheStep) ->
            val whole = row(name, ofTheStep)
            if (ANIMATED.none { name.startsWith(it) }) listOf(whole)
            else listOf(whole, row("$name, first 0.5 s", ofTheStep.map { PerfSession.StepWindow(name, it.start, minOf(it.end, it.start + 500_000_000L)) }))
        }
        val text = buildString {
            appendLine("# Noteelus perf run")
            appendLine()
            appendLine("A frame's time is the wait since the frame before it, or since the input that asked for it, without the main thread's quiet spells over 50 ms; " +
                "a frame missed a refresh of this ${f(1000 / refreshMillis)} Hz screen when it took more than ${f(1.5 * refreshMillis)} ms.")
            appendLine()
            appendLine("Start: first frame ${f(start.firstFrameMillis)} ms after the JVM started, first usable frame (the open note in the editor and the pane) at ${f(start.usableMillis)} ms.")
            appendLine()
            appendLine(TABLE_HEAD)
            appendLine(TABLE_RULE)
            rows.forEach { appendLine(it.line()) }
            // A step that drew nothing measured nothing: it must never read as a fast one
            val silent = rows.filter { it.stats.frames == 0 && !it.name.startsWith("idle") }.associate { it.name to "the window drew no frame during it" }
            if (failures.isNotEmpty() || silent.isNotEmpty()) {
                appendLine()
                appendLine("## What did not run as written")
                (failures + silent).forEach { (step, why) -> appendLine("- $step: $why") }
            }
            appendLine()
            appendLine("## Where the long frames (over $LONG_FRAME_MILLIS ms) spent their time")
            appendLine()
            appendLine("Each count is one reading of the main thread's stack, every 2 ms, during a long frame.")
            rows.filter { it.where != null && it.where.samples > 0 }.forEach { row ->
                val where = row.where!!
                appendLine()
                appendLine("### ${row.name}: ${row.longFrames} long frames, ${where.samples} readings")
                appendLine()
                appendLine("- by kind: " + where.kinds.joinToString(", ") { "${it.first} ${it.second}" })
                appendLine("- innermost function (the code that ran): " + where.innermost.joinToString(", ") { "${short(it.first)} ${it.second}" })
                appendLine("- innermost function of the app or of Compose: " + where.innermostAppOrCompose.joinToString(", ") { "${short(it.first)} ${it.second}" })
                appendLine("- functions of the app on the stack: " + where.app.joinToString(", ") { "${short(it.first)} ${it.second}" })
            }
            appendLine()
            appendLine("## Where the main thread spent each animation's first half second, every frame")
            appendLine()
            appendLine("The same readings over the whole first half second of the steps that animate, long frames or not: what each frame of the motion costs.")
            rows.filter { it.name.endsWith(", first 0.5 s") && it.whole != null && it.whole.samples > 0 }.forEach { row ->
                val where = row.whole!!
                appendLine()
                appendLine("### ${row.name}: ${where.samples} readings")
                appendLine()
                appendLine("- by kind: " + where.kinds.joinToString(", ") { "${it.first} ${it.second}" })
                appendLine("- innermost function: " + where.innermost.joinToString(", ") { "${short(it.first)} ${it.second}" })
                appendLine("- innermost function of the app or of Compose: " + where.innermostAppOrCompose.joinToString(", ") { "${short(it.first)} ${it.second}" })
                appendLine("- functions of the app on the stack: " + where.app.joinToString(", ") { "${short(it.first)} ${it.second}" })
                appendLine("- first function outside the text, drawing and runtime libraries: " + where.caller.joinToString(", ") { "${short(it.first)} ${it.second}" })
            }
            appendLine()
            appendLine("## The garbage collector")
            appendLine()
            val pauses = watchdog.pausesBetween(Long.MIN_VALUE, Long.MAX_VALUE)
            appendLine("${pauses.size} collections during the session, ${f(pauses.sumOf { it.millis })} ms in all, the longest ${f(pauses.maxOfOrNull { it.millis } ?: 0.0)} ms" +
                 " (" + pauses.groupBy { it.collector }.entries.joinToString { "${it.key}: ${it.value.size}, the longest ${f(it.value.maxOf { pause -> pause.millis })} ms" } + ").")
            appendLine()
            appendLine("## The machine")
            appendLine()
            environment.forEach { (what, value) -> appendLine("- $what: $value") }
        }
        file.writeText(text)
        File(file.parentFile, file.nameWithoutExtension + ".tsv").writeText(
            "first frame\t${start.firstFrameMillis}\nusable\t${start.usableMillis}\n" + rows.joinToString("\n") { it.tsv() } + "\n"
        )
        writeSummary(file.parentFile)
    }

    private fun row(name: String, ofTheStep: List<PerfSession.StepWindow>): Row {
        val times = mutableListOf<Double>()
        val renders = mutableListOf<Double>()
        val latencies = mutableListOf<Double>()
        val durations = mutableListOf<Double>()
        val longSamples = mutableListOf<Watchdog.Sample>()
        var busy = 0L
        var longFrames = 0
        val pauses = mutableListOf<Watchdog.GcPause>()
        val allSamples = mutableListOf<Watchdog.Sample>()
        ofTheStep.forEach { window ->
            allSamples += watchdog.samplesBetween(window.start, window.end)
            val indices = recorded.frames.indices.filter { recorded.frames[it].start in window.start..window.end }
            indices.forEach { index ->
                val frame = recorded.frames[index]
                val time = recorded.frameTimes[index]
                times += time
                renders += (frame.end - frame.start) / 1e6
                if (time > LONG_FRAME_MILLIS) {
                    longFrames++
                    longSamples += watchdog.samplesBetween(frame.end - (time * 1e6).toLong(), frame.end)
                }
            }
            // The gesture: the first inputs of the step, as a click's press and release, the last one
            val inputs = recorded.inputs.filter { it in window.start..window.end }
            val click = inputs.firstOrNull()?.let { first -> inputs.last { it - first < 30_000_000 } }
            if (click != null) {
                recorded.frames.firstOrNull { it.end > click }?.takeIf { it.end <= window.end }?.let { latencies += (it.end - click) / 1e6 }
                indices.lastOrNull()?.let { durations += (recorded.frames[it].end - click) / 1e6 }
            }
            busy += busyNanos(recorded.eventStarts, recorded.eventEnds, recorded.eventStarts.size, window.start, window.end)
            pauses += watchdog.pausesBetween(window.start, window.end)
        }
        val stats = frameStats(times.toDoubleArray(), refreshMillis)
        val renderSorted = renders.sorted()
        return Row(
            name = name,
            runs = ofTheStep.size,
            stats = stats,
            renderMedian = percentile(renderSorted, 50.0),
            renderWorst = renderSorted.lastOrNull() ?: 0.0,
            latencyMedian = percentile(latencies.sorted(), 50.0),
            latencyWorst = latencies.maxOrNull() ?: 0.0,
            lasts = percentile(durations.sorted(), 50.0),
            busyPerRun = busy / 1e6 / ofTheStep.size,
            gcCount = pauses.size,
            gcMillis = pauses.sumOf { it.millis },
            gcLongest = pauses.maxOfOrNull { it.millis } ?: 0.0,
            longFrames = longFrames,
            where = if (longSamples.isEmpty()) null else longFrameWhere(longSamples, watchdog.functions::name),
            whole = if (allSamples.isEmpty()) null else longFrameWhere(allSamples, watchdog.functions::name),
        )
    }

    class Row(
        val name: String, val runs: Int, val stats: FrameStats, val renderMedian: Double, val renderWorst: Double,
        val latencyMedian: Double, val latencyWorst: Double, val lasts: Double, val busyPerRun: Double,
        val gcCount: Int, val gcMillis: Double, val gcLongest: Double, val longFrames: Int, val where: LongFrameWhere?,
        val whole: LongFrameWhere?,
    ) {
        fun values(): List<Double> = listOf(
            runs.toDouble(), stats.frames.toDouble(), stats.median, stats.p90, stats.p99, stats.worst, stats.overARefresh.toDouble(), stats.over16.toDouble(), stats.over33.toDouble(),
            renderMedian, renderWorst, latencyMedian, latencyWorst, lasts, busyPerRun, gcCount.toDouble(), gcMillis, gcLongest,
        )

        fun line() = lineOf(name, values())
        fun tsv() = name + "\t" + values().joinToString("\t")
    }

    companion object {
        const val LONG_FRAME_MILLIS = 20.0
        private val ANIMATED = listOf("explorer", "Réglages", "block menu", "sub-menu", "notes", "layout", "lock")

        const val TABLE_HEAD = "| step | times | frames | frame median ms | p90 | p99 | worst | missed a refresh | > 16.7 ms | > 33 ms | drawing median ms | drawing worst | input to frame median ms | worst | lasts ms | main thread busy ms, each time | GC pauses | GC ms | longest GC ms |"
        const val TABLE_RULE = "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|"

        fun lineOf(name: String, values: List<Double>): String {
            val counts = setOf(0, 1, 6, 7, 8, 15)
            return "| $name | " + values.mapIndexed { index, value -> if (index in counts) value.toInt().toString() else f(value) }.joinToString(" | ") + " |"
        }

        fun f(value: Double): String = String.format(Locale.ROOT, "%.1f", value)

        // The class and method alone, the package left out
        fun short(name: String): String {
            val method = name.substringAfterLast('.')
            val owner = name.substringBeforeLast('.').substringAfterLast('.')
            return "`$owner.$method`"
        }

        // summary.md: for each step, the median of each number over the runs of the folder
        fun writeSummary(folder: File) {
            val runs = folder.listFiles { file -> file.name.endsWith(".tsv") }.orEmpty().sortedBy { it.name }
            if (runs.isEmpty()) return
            val starts = mutableMapOf<String, MutableList<Double>>()
            val steps = linkedMapOf<String, MutableList<List<Double>>>()
            runs.forEach { run ->
                run.readLines().filter { it.isNotBlank() }.forEach { line ->
                    val cells = line.split("\t")
                    if (cells.size == 2) starts.getOrPut(cells[0]) { mutableListOf() } += cells[1].toDouble()
                    else steps.getOrPut(cells[0]) { mutableListOf() } += cells.drop(1).map { it.toDouble() }
                }
            }
            fun median(values: List<Double>) = percentile(values.sorted(), 50.0)
            File(folder, "summary.md").writeText(buildString {
                appendLine("# Noteelus perf runs: the median of ${runs.size} runs (${runs.joinToString { it.nameWithoutExtension }})")
                appendLine()
                appendLine("Start: first frame ${f(median(starts["first frame"].orEmpty()))} ms after the JVM started, first usable frame ${f(median(starts["usable"].orEmpty()))} ms" +
                    " (each run: ${starts["first frame"].orEmpty().joinToString(" / ") { f(it) }} and ${starts["usable"].orEmpty().joinToString(" / ") { f(it) }}).")
                appendLine()
                appendLine(TABLE_HEAD)
                appendLine(TABLE_RULE)
                steps.forEach { (name, values) ->
                    val columns = values.first().indices.map { column -> median(values.mapNotNull { it.getOrNull(column) }) }
                    appendLine(lineOf(name, columns))
                }
            })
        }
    }
}
