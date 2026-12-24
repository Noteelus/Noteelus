package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.DesktopLayout
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.feature.editor.composition.noteeValueWords
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.runBlocking

private val REAL_PANE_AGREEMENT_KEYS = setOf(
    BenchKey.Backspace,
    BenchKey.Delete,
    BenchKey.Letter,
    BenchKey.Cut1,
)

private val TABLE_KINDS = setOf(
    BenchKind.TableHeader,
    BenchKind.TableCell,
    BenchKind.TableCaption,
)

private fun pickAgreementSamples(
    samples: List<BenchSampledTargetPlay>,
    targetCount: Int = 40,
): List<BenchSampledTargetPlay> {
    val candidates = samples.filter {
        it.key in REAL_PANE_AGREEMENT_KEYS && it.shownBefore.isNotEmpty()
    }
    if (candidates.isEmpty()) return emptyList()

    // Group by (note, kind, key, ok-vs-hole) and round-robin pick for broad coverage.
    val buckets = candidates.groupBy {
        listOf(it.noteName, it.kind.label, it.key.label, (it.pureClass == HoleClass.Ok).toString())
    }.entries.sortedBy { it.key.joinToString("|") }
        .map { (_, list) ->
            // Spread caret positions within each bucket.
            sampleEvenCarets(list.indices.toList(), list.size).map { list[it] }.toMutableList()
        }

    val selected = mutableListOf<BenchSampledTargetPlay>()
    while (selected.size < targetCount) {
        var addedAny = false
        for (bucket in buckets) {
            if (bucket.isEmpty()) continue
            val pickIndex = if (bucket.size == 1) 0 else bucket.size / 2
            selected += bucket.removeAt(pickIndex)
            addedAny = true
            if (selected.size >= targetCount) break
        }
        if (!addedAny) break
    }
    return selected
}

internal fun runRealPaneBench(
    notes: List<BenchNoteInput>,
    samples: List<BenchSampledTargetPlay>,
): BenchRealPaneSummary {
    val valise = notes.firstOrNull { it.name == "demo/lisbonne-valise.md" }
        ?: return skippedSummary("demo/lisbonne-valise.md not found")
    val budget = notes.firstOrNull { it.name == "demo/lisbonne-budget.md" }
        ?: return skippedSummary("demo/lisbonne-budget.md not found")

    val words = runBlocking { noteeValueWords() }
    val app = EditorTestApp()
    var scene: TestScene? = null

    try {
        val session = app.noteRepository.noteEditorSession
        val loadedFolderAndNotes = runBlocking {
            app.userPreferencesRepository.setLayout(LayoutMode.Rendered, DesktopLayout())
            app.folder("Démo", "Bench Valise" to valise.content, "Bench Budget" to budget.content)
        }
        val folder = loadedFolderAndNotes.first
        val entities = loadedFolderAndNotes.second
        val testScene = TestScene(1000, 2400) { App(AppConfiguration(1000.dp, 2400.dp)) }.also { scene = it }
        runBlocking {
            app.waitUntil("layout restored") { app.noteeManager.isLayoutRestored }
        }

        fun built(): String? = app.compositionViewModel.compositionUiState.paneBuiltText()

        fun waitTrue(timeoutMillis: Long = 1_500, condition: () -> Boolean): Boolean {
            val deadline = System.currentTimeMillis() + timeoutMillis
            while (true) {
                testScene.renderFrame()
                if (condition()) return true
                if (System.currentTimeMillis() > deadline) return false
                Thread.sleep(2)
            }
        }

        fun openNote(index: Int, text: String) {
            runBlocking {
                app.ui { app.clickNote(folder, entities[index]) }
                app.waitForEditorText(text)
            }
            waitTrue(4_000) { built() == text && testScene.texts.isNotEmpty() }
            repeat(3) { testScene.renderFrame() }
        }

        fun resetNoteIfDirty(originalText: String) {
            repeat(6) {
                if (app.editorText != originalText) {
                    runBlocking { app.ui { session.undo(app.bufferId) } }
                    waitTrue(1_000) { built() == app.editorText }
                }
            }
            waitTrue(2_000) { app.editorText == originalText && built() == originalText }
        }

        var focusedKey: Pair<String, Int>? = null

        fun scrollToTop() {
            repeat(4) {
                testScene.wheelAt(500f, 500f, deltaY = -900f)
                testScene.renderFrame()
            }
        }

        fun findBounds(shownText: String, occurrence: Int): Rect? {
            fun visibleMatches(): List<Rect> {
                val fromTexts = testScene.texts
                    .filter { (t, r) ->
                        t == shownText && r.width > 0f && r.height > 0f &&
                            r.left >= 0f && r.top >= 90f && r.bottom <= 2360f
                    }
                    .map { it.second }
                val focused = testScene.focusedBounds
                val combined = if (focused != null && testScene.focusedFieldText == shownText &&
                    focused.width > 0f && focused.height > 0f &&
                    focused.left >= 0f && focused.top >= 90f && focused.bottom <= 2360f &&
                    fromTexts.none {
                        kotlin.math.abs(it.top - focused.top) < 4f &&
                            kotlin.math.abs(it.left - focused.left) < 4f
                    }
                ) {
                    fromTexts + focused
                } else {
                    fromTexts
                }
                return combined.sortedWith(compareBy({ it.top.toInt() }, { it.left.toInt() }))
            }

            // Check the current viewport first for unique texts so already-visible items avoid scrolling.
            var matches = visibleMatches()
            if (occurrence == 0 && matches.isNotEmpty()) return matches[0]
            if (occurrence == 0) {
                var prevSignature = testScene.texts.take(3).map { it.first to it.second.top }
                for (step in 0 until 5) {
                    testScene.wheelAt(500f, 500f, deltaY = 500f)
                    testScene.renderFrame()
                    matches = visibleMatches()
                    if (matches.isNotEmpty()) return matches[0]
                    val signature = testScene.texts.take(3).map { it.first to it.second.top }
                    if (signature == prevSignature) break
                    prevSignature = signature
                }
            }

            scrollToTop()
            matches = visibleMatches()
            if (occurrence < matches.size) return matches[occurrence]

            var prevSignature = testScene.texts.take(3).map { it.first to it.second.top }
            for (step in 0 until 6) {
                testScene.wheelAt(500f, 500f, deltaY = 500f)
                testScene.renderFrame()
                matches = visibleMatches()
                if (occurrence < matches.size) return matches[occurrence]
                val signature = testScene.texts.take(3).map { it.first to it.second.top }
                if (signature == prevSignature) break
                prevSignature = signature
            }
            return null
        }

        fun focusTarget(shownText: String, occurrence: Int): Boolean {
            val key = shownText to occurrence
            if (focusedKey == key && testScene.focusedFieldText == shownText) return true
            val bounds = findBounds(shownText, occurrence) ?: return false
            val clickX = bounds.left + minOf(8f, bounds.width * 0.5f)
            val clickY = bounds.top + minOf(10f, bounds.height * 0.5f)
            testScene.clickAt(clickX, clickY)
            val ok = waitTrue(350) { testScene.focusedFieldText == shownText }
            focusedKey = if (ok) key else null
            return ok
        }

        fun placeCaret(start: Int, end: Int = start): Boolean {
            val current = testScene.focusedFieldText ?: return false
            val s = start.coerceIn(0, current.length)
            val e = end.coerceIn(0, current.length)
            testScene.selectInFocusedField(s, e)
            return waitTrue(250) {
                val sel = testScene.focusedFieldSelection
                sel != null && (sel == TextRange(s, e) || (s != e && sel.min <= s && sel.max >= e))
            }
        }

        // 1. Agreement on ~40 sampled pure plays across both Lisbonne notes.
        val noteIndexByName = mapOf(
            valise.name to 0,
            budget.name to 1,
        )
        val noteTextByName = mapOf(
            valise.name to valise.content,
            budget.name to budget.content,
        )

        val candidates = pickAgreementSamples(samples, targetCount = 80)
        var agreementPlays = 0
        var agreementMatches = 0
        var agreementDiffers = 0
        val agreementExamples = mutableListOf<String>()

        var openedNoteName: String? = null

        for (sample in candidates) {
            if (agreementPlays >= 40) break
            val noteIndex = noteIndexByName[sample.noteName] ?: continue
            val noteText = noteTextByName[sample.noteName] ?: continue
            if (openedNoteName != sample.noteName) {
                openNote(noteIndex, noteText)
                scrollToTop()
                focusedKey = null
                openedNoteName = sample.noteName
            } else {
                resetNoteIfDirty(noteText)
            }

            if (!focusTarget(sample.shownBefore, sample.occurrenceInNote)) continue
            val placed = when (sample.key) {
                BenchKey.Cut1 -> placeCaret(sample.caret, minOf(sample.shownBefore.length, sample.caret + 1))
                else -> placeCaret(sample.caret, sample.caret)
            }
            if (!placed) continue

            val beforeNote = app.editorText
            when (sample.key) {
                BenchKey.Backspace -> testScene.pressKey(Key.Backspace)
                BenchKey.Delete -> testScene.pressKey(Key.Delete)
                BenchKey.Letter -> testScene.typeText("x")
                BenchKey.Cut1 -> testScene.pressKey(Key.Backspace)
                else -> continue
            }

            // Wait briefly for state change; if refused, note stays equal cleanly.
            waitTrue(250) { app.editorText != beforeNote && built() == app.editorText }
            repeat(2) { testScene.renderFrame(); Thread.sleep(2) }

            val noteChanged = app.editorText != beforeNote
            val actualField = testScene.focusedFieldText ?: ""
            val actualSel = testScene.focusedFieldSelection
            val realClass = when {
                !noteChanged && actualField == sample.shownBefore -> HoleClass.Refused
                actualField == sample.expectedText &&
                    (sample.kind in TABLE_KINDS || actualSel == TextRange(sample.expectedCaret)) -> HoleClass.Ok
                sample.kind !in TABLE_KINDS && sample.kind != BenchKind.Code &&
                    benchHasExtraRawMark(actualField, sample.expectedText) -> HoleClass.RawMark
                else -> HoleClass.Wrong
            }

            agreementPlays++
            if (realClass == sample.pureClass) {
                agreementMatches++
            } else {
                agreementDiffers++
                agreementExamples += "| ${sample.noteName} ${sample.kind.label} ${sample.key.label}@${sample.caret} | ${sample.pureClass.label} | ${realClass.label} (${benchMdCell(actualField, 28)}) |"
            }

            if (noteChanged) {
                resetNoteIfDirty(noteText)
                focusedKey = null
            }
        }

        // 2. Borders between consecutive blocks of both Lisbonne notes.
        val borderRows = linkedMapOf(
            "BorderBackspace" to BenchCellCounts(),
            "BorderDelete" to BenchCellCounts(),
            "BorderLeft" to BenchCellCounts(),
            "BorderUp" to BenchCellCounts(),
            "BorderRight" to BenchCellCounts(),
            "BorderDown" to BenchCellCounts(),
        )
        val borderExamples = mutableListOf<String>()

        val borderNotes = listOf(0 to valise, 1 to budget)
        for ((noteIndex, benchNote) in borderNotes) {
            openNote(noteIndex, benchNote.content)
            scrollToTop()
            focusedKey = null
            val valueOf = benchValuesOf(benchNote.content, words)
            val allTargets = benchTargetPreviews(benchNote.content, valueOf)
                .filter { it.shownText.isNotEmpty() }

            val focusableTargets = mutableListOf<BenchTargetPreview>()
            for (t in allTargets) {
                if (findBounds(t.shownText, t.occurrenceInNote) != null) {
                    focusableTargets += t
                }
            }
            scrollToTop()

            for ((idx, target) in focusableTargets.withIndex()) {
                suspendOrRunBorderSet(
                    isFirst = (idx == 0),
                    isLast = (idx == focusableTargets.lastIndex),
                    target = target,
                    noteName = benchNote.name,
                    originalText = benchNote.content,
                    focus = { focusTarget(target.shownText, target.occurrenceInNote) },
                    place = { pos -> placeCaret(pos, pos) },
                    press = { key ->
                        focusedKey = null
                        testScene.pressKey(key)
                    },
                    render = { repeat(3) { testScene.renderFrame(); Thread.sleep(2) } },
                    stateSnapshot = {
                        listOf(
                            app.editorText,
                            testScene.focusedFieldText ?: "",
                            testScene.focusedFieldSelection?.toString() ?: "",
                            testScene.focusedBounds?.toString() ?: "",
                        )
                    },
                    resetDirty = {
                        resetNoteIfDirty(benchNote.content)
                        focusedKey = null
                    },
                    record = { borderName, cls, detail ->
                        borderRows[borderName] = borderRows.getValue(borderName).plus(cls)
                        if (cls != HoleClass.Ok) {
                            borderExamples += "$borderName | ${benchNote.name} | ${target.kind.label} | ${benchMdCell(target.shownText, 36)} | $detail"
                        }
                    },
                )
            }
        }

        return BenchRealPaneSummary(
            agreementPlays = agreementPlays,
            agreementMatches = agreementMatches,
            agreementDiffers = agreementDiffers,
            agreementExamples = agreementExamples,
            borderRows = borderRows,
            borderExamples = borderExamples.sorted(),
            skippedNote = null,
        )
    } catch (t: Throwable) {
        return skippedSummary("TestScene aborted: ${t::class.simpleName}: ${t.message}")
    } finally {
        scene?.close()
        app.close()
    }
}

private fun suspendOrRunBorderSet(
    isFirst: Boolean,
    isLast: Boolean,
    target: BenchTargetPreview,
    @Suppress("UNUSED_PARAMETER") noteName: String,
    @Suppress("UNUSED_PARAMETER") originalText: String,
    focus: () -> Boolean,
    place: (Int) -> Boolean,
    press: (Key) -> Unit,
    render: () -> Unit,
    stateSnapshot: () -> List<String>,
    resetDirty: () -> Unit,
    record: (String, HoleClass, String) -> Unit,
) {
    fun probe(borderName: String, caretPos: Int, key: Key) {
        if (!focus()) return
        if (!place(caretPos)) return
        val before = stateSnapshot()
        press(key)
        render()
        val after = stateSnapshot()
        if (after == before) {
            record(borderName, HoleClass.Refused, "nothing changed")
        } else {
            record(borderName, HoleClass.Ok, "changed")
            resetDirty()
        }
    }

    // A table cell is a one-line field of a spreadsheet: its edges do nothing there for Backspace, Delete,
    // Left and Right (Tab and Enter move between cells), as in a plain editor, so those are no holes
    val isCell = target.kind in TABLE_KINDS
    if (!isFirst) {
        if (!isCell) probe("BorderBackspace", 0, Key.Backspace)
        if (!isCell) probe("BorderLeft", 0, Key.DirectionLeft)
        probe("BorderUp", 0, Key.DirectionUp)
    }
    if (!isLast) {
        val len = target.shownText.length
        if (!isCell) probe("BorderDelete", len, Key.Delete)
        if (!isCell) probe("BorderRight", len, Key.DirectionRight)
        probe("BorderDown", len, Key.DirectionDown)
    }
}

private fun skippedSummary(reason: String) = BenchRealPaneSummary(
    agreementPlays = 0,
    agreementMatches = 0,
    agreementDiffers = 0,
    agreementExamples = emptyList(),
    borderRows = emptyMap(),
    borderExamples = emptyList(),
    skippedNote = reason,
)
