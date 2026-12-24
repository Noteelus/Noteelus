package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.feature.editor.composition.noteeValueWords
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.fail

internal data class BenchSuiteSummary(
    val pure: BenchRunResult,
    val noteCount: Int,
    val demoCount: Int,
    val generatedCount: Int,
    val realPane: BenchRealPaneSummary?,
    val elapsedMillis: Long,
)

internal data class BenchRealPaneSummary(
    val agreementPlays: Int,
    val agreementMatches: Int,
    val agreementDiffers: Int,
    val agreementExamples: List<String>,
    val borderRows: Map<String, BenchCellCounts>,
    val borderExamples: List<String>,
    val skippedNote: String? = null,
)

internal fun runPaneKeyBenchSuite(
    includeRealPane: Boolean = false,
    maxCaretsOnNonPriority: Int = 0,
): BenchSuiteSummary {
    val startNanos = System.nanoTime()
    val notes = allBenchNotes()
    val demoCount = notes.count { it.name.startsWith("demo/") }
    val generatedCount = notes.size - demoCount
    val words = runBlocking { noteeValueWords() }

    val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    val pool = Executors.newFixedThreadPool(threads)
    val perNoteResults = try {
        val futures = notes.map { note ->
            pool.submit(Callable {
                val valueOf = benchValuesOf(note.content, words)
                val limit = if (note.isPriority) 0 else maxCaretsOnNonPriority
                val collectSamples = note.name == "demo/lisbonne-valise.md" || note.name == "demo/lisbonne-budget.md"
                benchRunNotePure(
                    noteName = note.name,
                    note = note.content,
                    valueOf = valueOf,
                    includePhonePlays = true,
                    maxCaretsPerTarget = limit,
                    collectRealPaneSamples = collectSamples,
                )
            })
        }
        futures.map { it.get() }
    } finally {
        pool.shutdown()
    }

    val merged = mergePureResults(perNoteResults)
    val realPane = if (includeRealPane) {
        runRealPaneBench(notes, merged.samplesForRealPane)
    } else {
        null
    }
    val elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L

    return BenchSuiteSummary(
        pure = merged,
        noteCount = notes.size,
        demoCount = demoCount,
        generatedCount = generatedCount,
        realPane = realPane,
        elapsedMillis = elapsedMillis,
    )
}

private fun mergePureResults(results: List<BenchRunResult>): BenchRunResult {
    var totalPlays = 0
    var totalHoles = 0
    var staleCount = 0
    var targetCount = 0
    var totalCarets = 0
    var sampledCarets = 0
    val countsByCell = mutableMapOf<Pair<BenchKey, BenchKind>, BenchCellCounts>()
    val countsByClass = mutableMapOf<HoleClass, Int>()
    val countsByMark = mutableMapOf<Pair<MarkAtCaret, BenchKey>, BenchCellCounts>()
    val holes = mutableListOf<BenchHoleExample>()
    val samples = mutableListOf<BenchSampledTargetPlay>()

    for (res in results) {
        totalPlays += res.totalPlays
        totalHoles += res.totalHoles
        staleCount += res.staleCount
        targetCount += res.targetCount
        totalCarets += res.totalCarets
        sampledCarets += res.sampledCarets
        for ((cell, counts) in res.countsByCell) {
            countsByCell[cell] = (countsByCell[cell] ?: BenchCellCounts()).merge(counts)
        }
        for ((cls, count) in res.countsByClass) {
            countsByClass[cls] = (countsByClass[cls] ?: 0) + count
        }
        for ((mark, counts) in res.countsByMark) {
            countsByMark[mark] = (countsByMark[mark] ?: BenchCellCounts()).merge(counts)
        }
        holes += res.holes
        samples += res.samplesForRealPane
    }

    return BenchRunResult(
        totalPlays = totalPlays,
        totalHoles = totalHoles,
        staleCount = staleCount,
        targetCount = targetCount,
        totalCarets = totalCarets,
        sampledCarets = sampledCarets,
        countsByCell = countsByCell,
        countsByClass = countsByClass,
        countsByMark = countsByMark,
        holes = holes,
        samplesForRealPane = samples,
    )
}

private val EXAMPLE_ORDER = compareBy<BenchHoleExample>(
    { it.sourceBefore.length },
    { it.caret },
    { it.key.ordinal },
    { it.shownBefore.length },
    { it.noteName },
    { it.kind.ordinal },
    { it.punct },
    { it.caret },
    { it.holeClass.ordinal },
)

internal fun benchMdCell(raw: String, maxLen: Int = 44): String {
    val oneLine = raw
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("|", "\\|")
    val clipped = if (oneLine.length <= maxLen) oneLine else oneLine.take(maxLen - 1) + "…"
    return when {
        clipped.isEmpty() -> "`(empty)`"
        '`' !in clipped -> "`$clipped`"
        else -> "`` $clipped ``"
    }
}

private fun mdCell(raw: String, maxLen: Int = 44): String = benchMdCell(raw, maxLen)

// The text with the caret drawn as ▌ at its place, then cut to a window around it (see windowOf)
private fun markedAt(text: String, caret: Int): String {
    val at = caret.coerceIn(0, text.length)
    return windowOf(text.substring(0, at) + "▌" + text.substring(at), at)
}

// A text of more than 90 characters is cut to 45 characters on each side of the place at, with … at
// each cut end, so that what matters stays whole and the example stays deterministic
private fun windowOf(text: String, at: Int): String {
    if (text.length <= 90) return text
    val from = (at - 45).coerceAtLeast(0)
    val to = (at + 45).coerceAtMost(text.length)
    return (if (from > 0) "…" else "") + text.substring(from, to) + (if (to < text.length) "…" else "")
}

private fun formatRatio(counts: BenchCellCounts?): String {
    val c = counts ?: return "0/0"
    return "${c.holes}/${c.plays}"
}

internal fun renderHolesMarkdown(summary: BenchSuiteSummary): String {
    val pure = summary.pure
    val sb = StringBuilder()

    sb.appendLine("# Pane Key Bench — Baseline Holes")
    sb.appendLine()
    sb.appendLine("- Notes: ${summary.noteCount} (${summary.demoCount} demo + ${summary.generatedCount} generated)")
    sb.appendLine("- Targets: ${pure.targetCount}")
    sb.appendLine("- Carets played: ${pure.sampledCarets}/${pure.totalCarets}")
    sb.appendLine("- Pure plays: ${pure.totalPlays}")
    sb.appendLine("- Pure holes: ${pure.totalHoles}")
    sb.appendLine("- Stale results: ${pure.staleCount}")
    sb.appendLine()
    sb.appendLine("Classes: `ok` = matched expected text, caret, and invariants; `refused` = rejected edit / blocked cursor move; `rawmark` = leaked source syntax or error chip in shown text; `wrong` = mutated text/caret differently from expected; `exception` = threw; `stale` = writer/bench mismatch (bug if non-zero).")
    sb.appendLine()

    val editKeys = listOf(
        BenchKey.Backspace, BenchKey.Delete, BenchKey.Letter, BenchKey.Punct,
        BenchKey.Paste2, BenchKey.Cut1, BenchKey.Replace,
    )
    val navPhoneKeys = listOf(
        BenchKey.Left, BenchKey.Right, BenchKey.Composing, BenchKey.Commit,
        BenchKey.Autocorrect, BenchKey.DeleteSurrounding,
    )
    val allKeys = editKeys + navPhoneKeys

    fun appendKindTable(title: String, keys: List<BenchKey>) {
        sb.appendLine("## $title")
        sb.appendLine()
        sb.append("| Kind |")
        for (k in keys) sb.append(" ${k.label} |")
        sb.appendLine(" Total |")
        sb.append("|---|")
        repeat(keys.size) { sb.append("---:|") }
        sb.appendLine("---:|")

        val colTotals = keys.associateWith { BenchCellCounts() }.toMutableMap()
        var grand = BenchCellCounts()

        for (kind in BenchKind.entries) {
            var rowTotal = BenchCellCounts()
            sb.append("| ${kind.label} |")
            for (k in keys) {
                val cell = pure.countsByCell[k to kind] ?: BenchCellCounts()
                rowTotal = rowTotal.merge(cell)
                colTotals[k] = colTotals.getValue(k).merge(cell)
                grand = grand.merge(cell)
                sb.append(" ${formatRatio(cell)} |")
            }
            sb.appendLine(" ${formatRatio(rowTotal)} |")
        }
        sb.append("| **Total** |")
        for (k in keys) sb.append(" **${formatRatio(colTotals[k])}** |")
        sb.appendLine(" **${formatRatio(grand)}** |")
        sb.appendLine()
    }

    appendKindTable("Table 1 — Kind × Edit Key (`holes/plays`)", editKeys)
    appendKindTable("Table 2 — Kind × Navigation & Phone IME Key (`holes/plays`)", navPhoneKeys)

    sb.appendLine("## Table 3 — Class × Key")
    sb.appendLine()
    sb.append("| Class |")
    for (k in allKeys) sb.append(" ${k.label} |")
    sb.appendLine(" Total |")
    sb.append("|---|")
    repeat(allKeys.size) { sb.append("---:|") }
    sb.appendLine("---:|")

    fun classCountForKey(key: BenchKey, cls: HoleClass): Int {
        var sum = 0
        for (kind in BenchKind.entries) {
            val c = pure.countsByCell[key to kind] ?: continue
            sum += when (cls) {
                HoleClass.Ok -> c.plays - c.holes
                HoleClass.Refused -> c.refused
                HoleClass.RawMark -> c.rawMark
                HoleClass.Wrong -> c.wrong
                HoleClass.Exception -> c.exception
                HoleClass.Stale -> c.stale
                HoleClass.PaneDiffers -> 0
            }
        }
        return sum
    }

    for (cls in listOf(HoleClass.Ok, HoleClass.Refused, HoleClass.RawMark, HoleClass.Wrong, HoleClass.Exception, HoleClass.Stale)) {
        var rowSum = 0
        sb.append("| ${cls.label} |")
        for (k in allKeys) {
            val v = classCountForKey(k, cls)
            rowSum += v
            sb.append(" $v |")
        }
        sb.appendLine(" $rowSum |")
    }
    sb.append("| **Total holes** |")
    var grandHoles = 0
    for (k in allKeys) {
        val h = BenchKind.entries.sumOf { kind -> pure.countsByCell[k to kind]?.holes ?: 0 }
        grandHoles += h
        sb.append(" **$h** |")
    }
    sb.appendLine(" **$grandHoles** |")
    sb.append("| **Total plays** |")
    var grandPlays = 0
    for (k in allKeys) {
        val p = BenchKind.entries.sumOf { kind -> pure.countsByCell[k to kind]?.plays ?: 0 }
        grandPlays += p
        sb.append(" **$p** |")
    }
    sb.appendLine(" **$grandPlays** |")
    sb.appendLine()

    sb.appendLine("## Table 4 — Mark at Caret × Key (`holes/plays`)")
    sb.appendLine()
    sb.append("| Mark |")
    for (k in allKeys) sb.append(" ${k.label} |")
    sb.appendLine(" Total |")
    sb.append("|---|")
    repeat(allKeys.size) { sb.append("---:|") }
    sb.appendLine("---:|")

    val markColTotals = allKeys.associateWith { BenchCellCounts() }.toMutableMap()
    var markGrand = BenchCellCounts()
    for (mark in MarkAtCaret.entries) {
        var rowTotal = BenchCellCounts()
        sb.append("| ${mark.label} |")
        for (k in allKeys) {
            val cell = pure.countsByMark[mark to k] ?: BenchCellCounts()
            rowTotal = rowTotal.merge(cell)
            markColTotals[k] = markColTotals.getValue(k).merge(cell)
            markGrand = markGrand.merge(cell)
            sb.append(" ${formatRatio(cell)} |")
        }
        sb.appendLine(" ${formatRatio(rowTotal)} |")
    }
    sb.append("| **Total** |")
    for (k in allKeys) sb.append(" **${formatRatio(markColTotals[k])}** |")
    sb.appendLine(" **${formatRatio(markGrand)}** |")
    sb.appendLine()

    sb.appendLine("## Most Frequent Hole Shapes")
    sb.appendLine()
    val shapeCounts = pure.holes.groupingBy { it.shape }.eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    sb.appendLine("| # | Count | Shape (`class | kind | key | mark | pos`) |")
    sb.appendLine("|---:|---:|---|")
    shapeCounts.take(15).forEachIndexed { idx, (shape, count) ->
        sb.appendLine("| ${idx + 1} | $count | ${mdCell(shape, maxLen = 80)} |")
    }
    sb.appendLine()

    sb.appendLine("## Table 5 — Shortest Examples per Non-Empty Cell (up to 3)")
    sb.appendLine()
    sb.appendLine("The caret is drawn as ▌. Source = the source of the block (of the cell, for a table) the key was played in, line ends as ⏎. Mark = what is at the caret. A text longer than 90 characters is cut to a window around the caret.")
    sb.appendLine()
    sb.appendLine("| Key | Kind | Class | Note | Mark | Caret | Source | Shown | Expected | Got |")
    sb.append("|---|---|---|---|---|---:|---|---|---|---|")
    sb.appendLine()
    val holesByCell = pure.holes.groupBy { it.key to it.kind }
    for (k in BenchKey.entries) {
        for (kind in BenchKind.entries) {
            val list = holesByCell[k to kind]?.sortedWith(EXAMPLE_ORDER)?.take(3) ?: continue
            for (ex in list) {
                val keyName = if (ex.punct.isEmpty()) k.label else "${k.label}(${mdCell(ex.punct, maxLen = 8)})"
                val got = if (ex.holeClass == HoleClass.Refused) "refused: ${markedAt(ex.shownBefore, ex.caret)}" else markedAt(ex.actualText, ex.actualCaret)
                sb.appendLine(
                    "| $keyName | ${kind.label} | ${ex.holeClass.label} | ${ex.noteName} | ${ex.markAtCaret.label} | ${ex.caret} | " +
                        "${mdCell(windowOf(ex.sourceBefore.replace("\r\n", "\n").replace('\n', '⏎'), ex.sourceBefore.length / 2), 400)} | " +
                        "${mdCell(markedAt(ex.shownBefore, ex.caret), 400)} | ${mdCell(markedAt(ex.expectedText, ex.expectedCaret), 400)} | ${mdCell(got, 400)} |"
                )
            }
        }
    }
    sb.appendLine()

    sb.appendLine("## Part B — Real Pane (`TestScene`)")
    sb.appendLine()
    val rp = summary.realPane
    if (rp == null) {
        sb.appendLine("_Real pane pass disabled in this run._")
    } else if (rp.skippedNote != null) {
        sb.appendLine("_Skipped: ${rp.skippedNote}_")
    } else {
        sb.appendLine("### Agreement (sampled pure plays on `lisbonne-valise.md` & `lisbonne-budget.md`)")
        sb.appendLine()
        sb.appendLine("- Sampled plays: ${rp.agreementPlays}")
        sb.appendLine("- Matched pure outcome: ${rp.agreementMatches}")
        sb.appendLine("- `pane-differs`: ${rp.agreementDiffers}")
        sb.appendLine()
        if (rp.agreementExamples.isNotEmpty()) {
            sb.appendLine("| Sample | Pure | Real Pane |")
            sb.appendLine("|---|---|---|")
            for (line in rp.agreementExamples.take(10)) {
                sb.appendLine(line)
            }
            sb.appendLine()
        }
        sb.appendLine("### Borders between blocks (`lisbonne-valise.md` & `lisbonne-budget.md`)")
        sb.appendLine()
        sb.appendLine("| Border play | Holes (`refused`) / Plays |")
        sb.appendLine("|---|---:|")
        for ((name, counts) in rp.borderRows.entries.sortedBy { it.key }) {
            sb.appendLine("| $name | ${formatRatio(counts)} |")
        }
        sb.appendLine()
        if (rp.borderExamples.isNotEmpty()) {
            sb.appendLine("Shortest border hole examples:")
            sb.appendLine()
            for (ex in rp.borderExamples.take(15)) {
                sb.appendLine("- $ex")
            }
            sb.appendLine()
        }
    }

    return sb.toString()
}

internal fun baselineEntriesOf(summary: BenchSuiteSummary): List<Triple<String, String, Int>> {
    val entries = mutableListOf<Triple<String, String, Int>>()
    for (k in BenchKey.entries) {
        for (kind in BenchKind.entries) {
            val holes = summary.pure.countsByCell[k to kind]?.holes ?: 0
            entries += Triple(k.label, kind.label, holes)
        }
    }
    val rp = summary.realPane
    if (rp != null && rp.skippedNote == null) {
        entries += Triple("PaneAgreement", "All", rp.agreementDiffers)
        for ((borderName, counts) in rp.borderRows) {
            entries += Triple(borderName, "Border", counts.holes)
        }
    }
    return entries.sortedWith(compareBy({ it.first }, { it.second }))
}

internal fun renderBaselineText(entries: List<Triple<String, String, Int>>): String {
    val sb = StringBuilder()
    sb.appendLine("# Pane Key Bench baseline: sorted key|kind|holes (zeros included)")
    sb.appendLine("# Ratchet rule: every cell must remain <= baseline.")
    sb.appendLine("# To lower after fixing holes, delete this file and run PaneKeyBenchTest twice")
    sb.appendLine("# (first run writes baseline.txt and fails; second run verifies green),")
    sb.appendLine("# or lower only the improved counts in this file.")
    for ((k, kind, holes) in entries) {
        sb.appendLine("$k|$kind|$holes")
    }
    return sb.toString()
}

internal fun verifyRatchetAndWriteArtifacts(
    summary: BenchSuiteSummary,
    docsDir: File = benchDocsDir(),
) {
    docsDir.mkdirs()
    val holesFile = File(docsDir, "holes.md")
    holesFile.writeText(renderHolesMarkdown(summary))

    val currentEntries = baselineEntriesOf(summary)
    val baselineFile = File(docsDir, "baseline.txt")
    if (!baselineFile.exists() || baselineFile.readText().trim() == "# RESET") {
        baselineFile.writeText(renderBaselineText(currentEntries))
        fail("baseline written, run again")
    }

    val baselineMap = mutableMapOf<Pair<String, String>, Int>()
    baselineFile.readLines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
        val parts = trimmed.split('|')
        require(parts.size == 3) { "Invalid baseline line: $line" }
        baselineMap[parts[0] to parts[1]] = parts[2].toInt()
    }

    val firstExampleByCell = summary.pure.holes
        .groupBy { it.key.label to it.kind.label }
        .mapValues { (_, list) -> list.sortedWith(EXAMPLE_ORDER).first() }

    val regressed = mutableListOf<String>()
    val lowered = mutableListOf<String>()

    for ((keyLabel, kindLabel, actual) in currentEntries) {
        val base = baselineMap[keyLabel to kindLabel]
        if (base == null) {
            if (actual > 0) {
                regressed += "$keyLabel|$kindLabel: $actual > 0 (missing from baseline)"
            }
            continue
        }
        if (actual > base) {
            val ex = firstExampleByCell[keyLabel to kindLabel]
            val borderEx = if (kindLabel == "Border") {
                summary.realPane?.borderExamples?.firstOrNull { it.startsWith("$keyLabel ") }
            } else null
            val exDesc = when {
                ex != null -> " [1st: ${ex.noteName} caret=${ex.caret} ${mdCell(ex.shownBefore)} -> ${mdCell(ex.actualText)}]"
                borderEx != null -> " [1st: $borderEx]"
                else -> ""
            }
            regressed += "$keyLabel|$kindLabel: $actual > $base$exDesc"
        } else if (actual < base) {
            lowered += "$keyLabel|$kindLabel: $actual < $base"
        }
    }

    if (lowered.isNotEmpty()) {
        println("the baseline can be lowered: ${lowered.joinToString("; ")}")
    }
    if (regressed.isNotEmpty()) {
        fail("Pane key holes grew above baseline:\n" + regressed.joinToString("\n"))
    }
}
