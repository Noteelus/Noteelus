package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import com.melanoxy.noteelus.feature.editor.composition.noteeEditableText
import com.melanoxy.noteelus.feature.editor.composition.noteeValueWords
import com.melanoxy.noteelus.feature.pane.NOTEE_ATOMIC_TAG
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownTextEditor
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.feature.pane.typed
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaneKeyBenchModelTest {

    private fun atomicString(before: String, atomic: String, after: String): AnnotatedString = buildAnnotatedString {
        append(before)
        val start = length
        append(atomic)
        addStringAnnotation(NOTEE_ATOMIC_TAG, "value", start, length)
        append(after)
    }

    @Test
    fun nonAtomicCaretsExcludeAtomicInteriorAndMidSurrogate() {
        val text = atomicString("Coût ", "100 €", " net")
        val carets = benchNonAtomicCarets(text)
        // Atomic range is 5..10, so 6, 7, 8, 9 must be skipped while 5 and 10 stay valid carets.
        assertTrue(5 in carets)
        assertTrue(10 in carets)
        for (inside in 6..9) assertFalse(inside in carets, "caret $inside should be excluded inside atomic")

        val emoji = AnnotatedString("a👍b")
        val emojiCarets = benchNonAtomicCarets(emoji)
        // 👍 is UTF-16 indices 1..3, so index 2 splits the surrogate pair and must be excluded.
        assertEquals(listOf(0, 1, 3, 4), emojiCarets)
    }

    @Test
    fun backspaceAfterAtomicTakesWholeGroup() {
        val shown = atomicString("Coût ", "100 €", " net")
        val expected = assertNotNull(benchExpectedEdit(shown, caret = 10, key = BenchKey.Backspace))
        assertEquals("Coût  net", expected.text)
        assertEquals(5, expected.caret)
    }

    @Test
    fun deleteCutAndReplaceAtAtomicStartTakeWholeGroup() {
        val shown = atomicString("Coût ", "100 €", " net")
        val del = assertNotNull(benchExpectedEdit(shown, caret = 5, key = BenchKey.Delete))
        assertEquals("Coût  net", del.text)
        assertEquals(5, del.caret)

        val cut = assertNotNull(benchExpectedEdit(shown, caret = 5, key = BenchKey.Cut1))
        assertEquals("Coût  net", cut.text)
        assertEquals(5, cut.caret)

        val rep = assertNotNull(benchExpectedEdit(shown, caret = 5, key = BenchKey.Replace))
        assertEquals("Coût ab net", rep.text)
        assertEquals(7, rep.caret)
    }

    @Test
    fun arrowsStepWholeAtomicGroup() {
        val shown = atomicString("Coût ", "100 €", " net")
        val right = assertNotNull(benchExpectedEdit(shown, caret = 5, key = BenchKey.Right))
        assertEquals(shown.text, right.text)
        assertEquals(10, right.caret)

        val left = assertNotNull(benchExpectedEdit(shown, caret = 10, key = BenchKey.Left))
        assertEquals(shown.text, left.text)
        assertEquals(5, left.caret)
    }

    @Test
    fun caretAfterLiteralStarDeletesAndInsertsPlainly() {
        val shown = AnnotatedString("a*b")
        val bs = assertNotNull(benchExpectedEdit(shown, caret = 2, key = BenchKey.Backspace))
        assertEquals("ab", bs.text)
        assertEquals(1, bs.caret)

        val ins = assertNotNull(benchExpectedEdit(shown, caret = 2, key = BenchKey.Letter))
        assertEquals("a*xb", ins.text)
        assertEquals(3, ins.caret)

        val left = assertNotNull(benchExpectedEdit(shown, caret = 2, key = BenchKey.Left))
        assertEquals("a*b", left.text)
        assertEquals(1, left.caret)

        // Borders (Backspace at 0, Left at 0, Delete at end, Right at end) are excluded from Part A.
        assertNull(benchExpectedEdit(shown, caret = 0, key = BenchKey.Backspace))
        assertNull(benchExpectedEdit(shown, caret = 0, key = BenchKey.Left))
        assertNull(benchExpectedEdit(shown, caret = 3, key = BenchKey.Delete))
        assertNull(benchExpectedEdit(shown, caret = 3, key = BenchKey.Right))
    }

    @Test
    fun classifierDistinguishesOkRefusedStaleExceptionRawMarkAndWrong() {
        val baseBlock = NoteePaneBlock(0, "abc")
        val baseInline = parseNoteeInline("abc")

        fun runWithResult(
            key: BenchKey,
            caret: Int = 1,
            punct: String = "",
            shownBefore: String = "abc",
            resultProvider: (base: String) -> NoteeShownWritten,
        ): HoleClass {
            val shown = AnnotatedString(shownBefore)
            val expected = assertNotNull(benchExpectedEdit(shown, caret, key, punct))
            var writtenCalls = 0
            var wasStale = false
            var wasRefused = false
            var writtenBlockText: String? = null
            val editing = NoteeShownEditing(
                block = baseBlock,
                write = { _, _, _, _, _, typed, _ ->
                    writtenCalls++
                    when (val res = resultProvider(typed)) {
                        is NoteeShownWritten.Written -> {
                            writtenBlockText = res.block.text
                            res
                        }
                        NoteeShownWritten.Refused -> {
                            wasRefused = true
                            res
                        }
                        NoteeShownWritten.Stale -> {
                            wasStale = true
                            res
                        }
                    }
                },
                isInNote = { true },
                onUndo = {},
                onRedo = {},
                onFocusChange = { _, _ -> },
            )
            val editor = NoteeShownTextEditor(shown, baseBlock, editing)
            editor.startAt(caret)
            return benchExecuteAndClassifyEditorPlay(
                editor = editor,
                shownBefore = shown,
                beforeInline = parseNoteeInline(shownBefore),
                caret = caret,
                key = key,
                punct = punct,
                expected = expected,
                isPlain = false,
                valueOf = { NoteeShownValue(it, isChip = false) },
                writeCount = { writtenCalls },
                wasStale = { wasStale },
                wasRefused = { wasRefused },
                writtenBlockSource = { writtenBlockText },
            )
        }

        // Ok
        assertEquals(
            HoleClass.Ok,
            runWithResult(BenchKey.Letter, caret = 1) {
                NoteeShownWritten.Written(NoteePaneBlock(0, "axbc"), AnnotatedString("axbc"))
            },
        )
        // Refused
        assertEquals(
            HoleClass.Refused,
            runWithResult(BenchKey.Punct, caret = 1, punct = "*") { NoteeShownWritten.Refused },
        )
        // Stale
        assertEquals(
            HoleClass.Stale,
            runWithResult(BenchKey.Letter, caret = 1) { NoteeShownWritten.Stale },
        )
        // Exception
        assertEquals(
            HoleClass.Exception,
            runWithResult(BenchKey.Letter, caret = 1) { throw IllegalStateException("boom") },
        )
        // RawMark before Wrong: leaked ** into shown text
        assertEquals(
            HoleClass.RawMark,
            runWithResult(BenchKey.Letter, caret = 1) {
                NoteeShownWritten.Written(NoteePaneBlock(0, "**axbc**"), AnnotatedString("**axbc**"))
            },
        )
        // Wrong: dropped character without extra raw marks
        assertEquals(
            HoleClass.Wrong,
            runWithResult(BenchKey.Punct, caret = 1, punct = "*") {
                NoteeShownWritten.Written(NoteePaneBlock(0, "abc"), AnnotatedString("abc"))
            },
        )
        // Wrong: unknown $ chip appeared when typing a letter after a valid value
        val valBefore = parseNoteeInline("\$a") { NoteeShownValue("10", isChip = false) }
        val valEditor = NoteeShownTextEditor(
            shown = noteeEditableText("\$a", { NoteeShownValue("10", isChip = false) }, lightNoteeColors()),
            block = NoteePaneBlock(0, "\$a"),
            editing = NoteeShownEditing(
                block = NoteePaneBlock(0, "\$a"),
                write = { _, _, _, _, _, _, _ ->
                    NoteeShownWritten.Written(
                        NoteePaneBlock(0, "\$ax"),
                        AnnotatedString("?ax"),
                    )
                },
                isInNote = { true },
                onUndo = {},
                onRedo = {},
                onFocusChange = { _, _ -> },
            ),
        )
        valEditor.startAt(2)
        val chipExpect = assertNotNull(benchExpectedEdit(valEditor.value.annotatedString, 2, BenchKey.Letter))
        var dummyRefused = false
        val chipClass = benchExecuteAndClassifyEditorPlay(
            editor = valEditor,
            shownBefore = valEditor.value.annotatedString,
            beforeInline = valBefore,
            caret = 2,
            key = BenchKey.Letter,
            punct = "",
            expected = chipExpect,
            isPlain = false,
            valueOf = { name ->
                if (name == "a") NoteeShownValue("10", isChip = false)
                else NoteeShownValue("?$name", isChip = true)
            },
            writeCount = { 1 },
            wasStale = { false },
            wasRefused = { dummyRefused },
            writtenBlockSource = { "\$ax" },
        )
        assertEquals(HoleClass.RawMark, chipClass)

        // Composing that triggers a write must be classified as Wrong
        val compShown = AnnotatedString("abc")
        val compExpected = assertNotNull(benchExpectedEdit(compShown, 1, BenchKey.Composing))
        assertEquals(
            HoleClass.Wrong,
            benchClassifyComposingResult(
                expected = compExpected,
                beforeText = "abc",
                afterValue = TextFieldValue(compExpected.text, TextRange(compExpected.caret), composition = compExpected.composition),
                writeCount = 1,
                wasStale = false,
                wasRefused = false,
                threw = false,
            ),
        )
    }

    @Test
    fun purePassIsDeterministicAndHasZeroStale() {
        val words = runBlocking { noteeValueWords() }
        val note = """
            ::var[Prix]{x=12}

            # Titre *italique*

            Paragraphe **gras** et ${'$'}x et `code`.

            > Une citation

            > [!tip] Astuce
            > Corps de l'encadré

            - Puce simple
              1. Numéro dedans
              - [ ] Case

            :::details[Détails]
            Contenu dedans.
            :::

            ```kotlin
            val a = 1
            ```

            Table: Compte
            | Nom | Valeur |
            |:---|---:|
            | A | =x |
        """.trimIndent()
        val valueOf = benchValuesOf(note, words)
        val first = benchRunNotePure(noteName = "fixture.md", note = note, valueOf = valueOf, includePhonePlays = true)
        val second = benchRunNotePure(noteName = "fixture.md", note = note, valueOf = valueOf, includePhonePlays = true)

        assertTrue(first.totalPlays > 0, "expected plays on fixture")
        assertEquals(0, first.staleCount, "fixture must produce zero Stale results")
        assertEquals(first.countsByCell, second.countsByCell)
        assertEquals(first.countsByClass, second.countsByClass)
        assertEquals(first.holes, second.holes)
    }
}
