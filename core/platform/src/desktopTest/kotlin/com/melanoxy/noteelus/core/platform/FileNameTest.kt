package com.melanoxy.noteelus.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The name a note or a folder gets as a file, on every system the file may reach
class FileNameTest {

    private fun fileName(title: String) = fileNameFor(title, "Sans titre", "md")

    @Test
    fun aPlainTitleStaysAsItIs() {
        assertEquals("Courses", fileName("Courses"))
        assertEquals("Idées d'été à Noël", fileName("Idées d'été à Noël"))
        assertEquals("Plan 🚀 2026 👩‍💻", fileName("Plan 🚀 2026 👩‍💻"))
        assertEquals("v1.2 (brouillon)", fileName("v1.2 (brouillon)"))
    }

    @Test
    fun eachForbiddenCharacterBecomesADash() {
        assertEquals("a-b-c-d-e-f-g-h-i-j", fileName("a/b\\c:d*e?f\"g<h>i|j"))
        assertEquals("-etc-passwd", fileName("/etc/passwd"))
        assertEquals("-", fileName("../.."))
    }

    @Test
    fun eachControlCharacterBecomesADash() {
        assertEquals("a-b-c-d-e-f", fileName("a\tb\nc\rd\u0000e\u007Ff"))
    }

    @Test
    fun dotsAndSpacesAtEitherEndAreTrimmed() {
        assertEquals("Note", fileName("  ..Note.. "))
        assertEquals("caché", fileName(".caché"))
        assertEquals("a . b", fileName(" a . b ."))
    }

    // « é » typed on a phone is one character, a name from the Mac may have « e » then the accent
    @Test
    fun anAccentIsWrittenAsOneCharacterWithItsLetter() {
        assertEquals("Caf\u00E9 cr\u00E8me", fileName("Cafe\u0301 cre\u0300me"))
    }

    @Test
    fun aTitleWithNothingLeftIsUntitled() {
        assertEquals("Sans titre", fileName(""))
        assertEquals("Sans titre", fileName("   "))
        assertEquals("Sans titre", fileName("..."))
        assertEquals("Sans titre", fileName(" . . "))
        assertEquals("Untitled", fileNameFor("", "Untitled", "md"))
    }

    @Test
    fun aLongTitleIsCutAtAHundredCharacters() {
        val title = "Une très longue note ".repeat(15) // 315 characters
        assertEquals(title.take(100).trimEnd(), fileName(title))
        assertEquals("a".repeat(100), fileName("a".repeat(300)))
    }

    @Test
    fun theCutNeverSplitsAnEmoji() {
        val rocket = "🚀"

        // The rocket takes the 100th and 101st characters: it goes whole
        assertEquals("a".repeat(99), fileName("a".repeat(99) + rocket + "b"))
        // The rocket ends on the 100th character: it stays whole
        assertEquals("a".repeat(98) + rocket, fileName("a".repeat(98) + rocket + "b"))

        val emojis = fileName(rocket.repeat(150))
        assertEquals(rocket.repeat(50), emojis)
        assertFalse(emojis.last().isHighSurrogate())
    }

    @Test
    fun spacesAndDotsBeforeTheTitleDoNotCountInTheHundred() {
        assertEquals("a".repeat(100), fileName(" . ." + "a".repeat(100)))
    }

    @Test
    fun theCutLeavesNoSpaceOrDotAtTheEnd() {
        assertEquals("a".repeat(98), fileName("a".repeat(98) + " .b"))
    }

    // ext4 and f2fs, on Android and Linux, take 255 bytes of UTF-8 for a name with its extension.
    // A Chinese character takes 3 of them, an emoji 4
    @Test
    fun aNameHoldsInTwoHundredAndFiftyFiveBytesWithItsExtension() {
        val kanji = "漢".repeat(100)

        assertEquals("漢".repeat(84), fileName(kanji)) // and « .md »
        assertEquals("漢".repeat(83), fileNameFor(kanji, "Sans titre", "zip"))
        // The rocket does not hold whole, it goes whole
        assertEquals("漢".repeat(83), fileName("漢".repeat(83) + "🚀"))
        // The cut leaves no space or dot at the end
        assertEquals("漢".repeat(83), fileName("漢".repeat(83) + " .漢"))
    }

    @Test
    fun aTwinHoldsInTwoHundredAndFiftyFiveBytesWithItsNumber() {
        val names = UniqueFileNames("Sans titre", "md")
        val kanji = "漢".repeat(100)

        val twins = listOf(names.next(kanji), names.next(kanji))

        assertEquals(listOf("漢".repeat(84), "漢".repeat(82) + " (2)"), twins)
        twins.forEach { assertTrue("$it.md".encodeToByteArray().size <= 255, it) }
    }

    @Test
    fun aNameWindowsKeepsForADeviceGetsADash() {
        assertEquals("CON-", fileName("CON"))
        assertEquals("nul-", fileName("nul"))
        assertEquals("Aux-", fileName("Aux"))
        assertEquals("PRN-", fileName("PRN"))
        assertEquals("COM1-", fileName("COM1"))
        assertEquals("lpt9-", fileName("lpt9"))
        // Windows reads « NUL.txt.md » as NUL too
        assertEquals("NUL-.txt", fileName("NUL.txt"))
        // and drops the spaces before that dot: « CON .txt » is CON
        assertEquals("CON- .txt", fileName("CON .txt"))
        assertEquals("nul-  .md", fileName("nul  .md"))
        // Only the whole name before the first dot
        assertEquals("Console", fileName("Console"))
        assertEquals("CONTACT", fileName("CONTACT"))
        assertEquals("COM10", fileName("COM10"))
        assertEquals("Mon CON", fileName("Mon CON"))
    }

    @Test
    fun aTwinGetsANumber() {
        val names = UniqueFileNames("Sans titre", "md")

        assertEquals(
            listOf("Note", "Note (2)", "Note (3)", "Idées", "Idées (2)"),
            listOf("Note", "Note", "Note", "Idées", "Idées").map { names.next(it) }
        )
    }

    // The Mac and Windows would write « Note.md » and « note.md » to one file
    @Test
    fun twinsAreFoundWhateverTheirCase() {
        val names = UniqueFileNames("Sans titre", "md")

        assertEquals(
            listOf("Note", "note (2)", "NOTE (3)", "Été", "éTÉ (2)"),
            listOf("Note", "note", "NOTE", "Été", "éTÉ").map { names.next(it) }
        )
    }

    // The Mac takes « é » and « e » then the accent for one name, as it does for « É »
    @Test
    fun twinsAreFoundWhateverWayTheirAccentsAreWritten() {
        val names = UniqueFileNames("Sans titre", "md")

        assertEquals(
            listOf("Caf\u00E9", "Caf\u00E9 (2)", "CAF\u00C9 (3)"),
            listOf("Caf\u00E9", "Cafe\u0301", "CAFE\u0301").map { names.next(it) }
        )
    }

    // A title that reads like a twin's name does not take it from the twin
    @Test
    fun aNumberAlreadyTakenIsSkipped() {
        val names = UniqueFileNames("Sans titre", "md")

        assertEquals(
            listOf("Note (2)", "Note", "Note (3)", "Note (2) (2)"),
            listOf("Note (2)", "Note", "Note", "Note (2)").map { names.next(it) }
        )
    }

    @Test
    fun twinsAreComparedAfterTheRule() {
        val names = UniqueFileNames("Sans titre", "md")
        val long = "a".repeat(300)

        assertEquals(
            listOf("a-b", "a-b (2)", "Sans titre", "Sans titre (2)", "a".repeat(100), "a".repeat(100) + " (2)"),
            listOf("a/b", "a:b", "", "...", long, long + "b").map { names.next(it) }
        )
    }
}
