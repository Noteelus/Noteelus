package com.melanoxy.noteelus.notee

import com.melanoxy.noteelus.core.notee.NOTEE_PICTURE_RATIO
import com.melanoxy.noteelus.core.notee.NOTEE_PICTURE_RATIO_ORIGINAL
import com.melanoxy.noteelus.core.notee.NOTEE_VIDEO_POSTER
import com.melanoxy.noteelus.core.notee.NoteeEdit
import com.melanoxy.noteelus.core.notee.NoteePictureAlign
import com.melanoxy.noteelus.core.notee.NoteePictureCrop
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.core.notee.noteeGalleryOrderEdits
import com.melanoxy.noteelus.core.notee.noteePictureCropFrameValue
import com.melanoxy.noteelus.core.notee.noteePictureCropValue
import com.melanoxy.noteelus.core.notee.noteePictureKeyEdit
import com.melanoxy.noteelus.core.notee.noteePictureKeyRemoval
import com.melanoxy.noteelus.core.notee.noteePictureReset
import com.melanoxy.noteelus.core.notee.noteePictureWidthValue
import com.melanoxy.noteelus.core.notee.noteeVideoLookOf
import com.melanoxy.noteelus.core.notee.noteeVideoPosterValue
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.core.notee.withNoteeEdits
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.noteePictureDecodeSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What the {…} after a picture says of it, and the edits that write one key of it (4.14)
class NoteePictureTest {

    private fun lookOf(line: String) = readNoteeEmbeds(line)!!.single().look

    // ---- READING ----

    @Test
    fun eachKeyIsReadAlone() {
        assertEquals(NoteePictureLook(width = 0.6f), lookOf("![a](a.jpg){w=60%}"))
        assertEquals(NoteePictureLook(width = 0.625f), lookOf("![a](a.jpg){w=62.5%}"))
        assertEquals(NoteePictureLook(width = 0.6f), lookOf("![a](a.jpg){w=60}"))
        assertEquals(NoteePictureLook(width = 0.05f), lookOf("![a](a.jpg){w=5%}"))
        assertEquals(NoteePictureLook(width = 1f), lookOf("![a](a.jpg){w=100%}"))
        assertEquals(NoteePictureLook(align = NoteePictureAlign.Left), lookOf("![a](a.jpg){align=left}"))
        assertEquals(NoteePictureLook(align = NoteePictureAlign.Center), lookOf("![a](a.jpg){align=center}"))
        assertEquals(NoteePictureLook(align = NoteePictureAlign.Right), lookOf("![a](a.jpg){align=right}"))
        assertEquals(NoteePictureLook(crop = NoteePictureCrop(0.1f, 0.05f, 0.8f, 0.9f)), lookOf("![a](a.jpg){crop=10,5,80,90}"))
        listOf(90, 180, 270).forEach { assertEquals(NoteePictureLook(rotation = it), lookOf("![a](a.jpg){rot=$it}")) }
        assertEquals(NoteePictureLook(), lookOf("![a](a.jpg){rot=0}"))
        assertTrue(lookOf("![a](a.jpg){rot=0}").isPlain)
        assertEquals(NoteePictureLook(), lookOf("![a](a.jpg)"))
    }

    @Test
    fun theKeysAreReadTogetherInAnyOrderAndAnyCase() {
        val all = NoteePictureLook(0.6f, NoteePictureAlign.Center, NoteePictureCrop(0.1f, 0.05f, 0.8f, 0.9f), 90)
        assertEquals(all, lookOf("![Reçu](a7e2.jpg){w=60% align=center crop=10,5,80,90 rot=90}"))
        assertEquals(all, lookOf("![Reçu](a7e2.jpg){ rot=90  crop=10,5,80,90 align=center w=60% }"))
        assertEquals(all, lookOf("![Reçu](a7e2.jpg){W=60% Align=Center CROP=10,5,80,90 Rot=90}"))
        assertEquals(all, lookOf("![Reçu](a7e2.jpg){w=\"60%\" align=«center» crop=10,5,80,90 rot=90}"))
        assertFalse(all.isPlain)
    }

    @Test
    fun aValueThatDoesNotReadIsIgnoredWithTheWarningDot() {
        listOf(
            "w=3%", "w=120%", "w=abc", "w=-10%", "w=60%%", "w=60,5%", "w=", "w",
            "align=middle", "align=",
            "crop=10,5,80", "crop=50,0,60,100", "crop=0,50,100,60", "crop=0,0,0,100", "crop=a,b,c,d", "crop=0,0,100,100,1", "crop=\"0\",0,50,50",
            "rot=45", "rot=360", "rot=-90", "rot=90.0",
        ).forEach { group ->
            assertEquals(NoteePictureLook(hasIgnoredKeys = true), lookOf("![a](a.jpg){$group}"), group)
        }
        // The others still read
        assertEquals(NoteePictureLook(width = 0.5f, rotation = 90, hasIgnoredKeys = true), lookOf("![a](a.jpg){w=50% align=middle rot=90}"))
    }

    @Test
    fun aKeyNotKnownAKeyWrittenTwiceAndAReservedWordAreIgnoredWithTheDot() {
        assertEquals(NoteePictureLook(hasIgnoredKeys = true), lookOf("![a](a.jpg){width=50%}"))
        assertEquals(NoteePictureLook(width = 0.5f, hasIgnoredKeys = true), lookOf("![a](a.jpg){w=50% zoom=2}"))
        // The first of two is the one read
        assertEquals(NoteePictureLook(width = 0.5f, hasIgnoredKeys = true), lookOf("![a](a.jpg){w=50% w=80%}"))
        assertEquals(NoteePictureLook(width = 0.5f, hasIgnoredKeys = true), lookOf("![a](a.jpg){w=50% #grand}"))
        assertEquals(NoteePictureLook(width = 0.5f, hasIgnoredKeys = true), lookOf("![a](a.jpg){.photo w=50%}"))
        assertEquals(NoteePictureLook(), lookOf("![a](a.jpg){}"))
    }

    @Test
    fun eachPictureOfALineHasItsOwnLookAndItsPlaceInTheLine() {
        val line = "![a](a.jpg){rot=90} ![b](b.jpg) ![c](c.jpg){crop=0,0,50,50}"
        val embeds = readNoteeEmbeds(line)!!
        assertEquals(listOf(90, 0, 0), embeds.map { it.look.rotation })
        assertEquals(listOf(null, null, NoteePictureCrop(0f, 0f, 0.5f, 0.5f)), embeds.map { it.look.crop })
        assertEquals(listOf("![a](a.jpg){rot=90}", "![b](b.jpg)", "![c](c.jpg){crop=0,0,50,50}"), embeds.map { line.substring(it.start, it.end) })
    }

    // ---- WRITING ONE KEY ----

    private fun written(text: String, embed: Int, key: String, value: String) =
        text.withNoteeEdits(listOfNotNull(noteePictureKeyEdit(text, embed, key, value)))

    @Test
    fun aKeyIsWrittenIntoANewGroupWhenThePictureHasNone() {
        assertEquals("![a](a.jpg){w=60%}", written("![a](a.jpg)", 0, "w", "60%"))
        assertEquals("![a](a.jpg) ![b](b.jpg){rot=90}", written("![a](a.jpg) ![b](b.jpg)", 12, "rot", "90"))
    }

    @Test
    fun aKeyHeldIsWrittenOverItsValueOnlyAndTheOthersStayAsTyped() {
        val text = "![a](a.jpg){ rot=90  #x zoom=2 Align=\"left\" w=10% w=20% }"
        assertEquals("![a](a.jpg){ rot=180  #x zoom=2 Align=\"left\" w=10% w=20% }", written(text, 0, "rot", "180"))
        assertEquals("![a](a.jpg){ rot=90  #x zoom=2 Align=center w=10% w=20% }", written(text, 0, "align", "center"))
        // The first of two
        assertEquals("![a](a.jpg){ rot=90  #x zoom=2 Align=\"left\" w=60% w=20% }", written(text, 0, "w", "60%"))
        // The smallest edit: the value alone
        assertEquals(NoteeEdit(17, 19, "180"), noteePictureKeyEdit(text, 0, "rot", "180"))
    }

    @Test
    fun aKeyNotHeldIsAddedAfterTheLastOneKeepingTheSpaces() {
        assertEquals("![a](a.jpg){rot=90 w=60%}", written("![a](a.jpg){rot=90}", 0, "w", "60%"))
        assertEquals("![a](a.jpg){ rot=90 w=60% }", written("![a](a.jpg){ rot=90 }", 0, "w", "60%"))
        assertEquals("![a](a.jpg){w=60%}", written("![a](a.jpg){}", 0, "w", "60%"))
        assertEquals("![a](a.jpg){w=60% }", written("![a](a.jpg){ }", 0, "w", "60%"))
    }

    // Whatever the group holds, the key written reads after the edit, and the rest of the group stays
    // as typed: a #word or a .word right after the { is not glued to the new value
    @Test
    fun aKeyWrittenAlwaysReadsAndKeepsTheRestOfTheGroup() {
        listOf("{}", "{ }", "{#x}", "{.a}", "{ #x }", "{w}", "{#x rot=90}", "{rot=90 #x}", "{.a #b}").forEach { group ->
            val text = "![a](a.jpg)$group"
            val edited = written(text, 0, "w", "60%")
            val look = readNoteeEmbeds(edited)!!.single().look
            assertEquals(0.6f, look.width, edited)
            val words = Regex("""[#.]\w+|rot=90""")
            assertEquals(words.findAll(group).map { it.value }.toList(), words.findAll(edited.removePrefix("![a](a.jpg)")).map { it.value }.toList(), edited)
            assertEquals(lookOf(text).hasIgnoredKeys && group != "{w}", look.hasIgnoredKeys, edited)
        }
    }

    @Test
    fun anEmptyValueOrAFlagIsWrittenOver() {
        assertEquals("![a](a.jpg){w=60% rot=90}", written("![a](a.jpg){w= rot=90}", 0, "w", "60%"))
        assertEquals("![a](a.jpg){rot=90 w=60%}", written("![a](a.jpg){rot=90 w}", 0, "w", "60%"))
    }

    @Test
    fun theEditsAreInTheOffsetsOfTheBlockAndFindThePictureOnItsLine() {
        val block = "Avant\r\n![a](a.jpg){w=50%} ![b](b.jpg)\nAprès"
        assertEquals("Avant\r\n![a](a.jpg){w=50%} ![b](b.jpg){crop=0,0,50,50}\nAprès", written(block, 26, "crop", "0,0,50,50"))
        assertEquals("Avant\r\n![a](a.jpg){w=75%} ![b](b.jpg)\nAprès", written(block, 7, "w", "75%"))
        // No picture starts there
        assertNull(noteePictureKeyEdit(block, 8, "w", "60%"))
        assertNull(noteePictureKeyEdit(block, 0, "w", "60%"))
        assertNull(noteePictureKeyEdit("texte ![a](a.jpg)", 6, "w", "60%"))
        // A lone \r ends a line too
        assertEquals("Avant\r![a](a.jpg){w=60%}", written("Avant\r![a](a.jpg)", 6, "w", "60%"))
    }

    @Test
    fun resetTakesTheWholeGroupAway() {
        assertEquals("![a](a.jpg) ![b](b.jpg)", "![a](a.jpg){w=60% zoom=2} ![b](b.jpg)".withNoteeEdits(listOf(noteePictureReset("![a](a.jpg){w=60% zoom=2} ![b](b.jpg)", 0)!!)))
        assertNull(noteePictureReset("![a](a.jpg)", 0))
    }

    @Test
    fun removingAKeyTakesItAndItsSpacesAway() {
        fun removed(text: String, key: String) = text.withNoteeEdits(listOfNotNull(noteePictureKeyRemoval(text, 0, key)))
        assertEquals("![a](a.jpg){w=60%}", removed("![a](a.jpg){w=60% rot=270}", "rot"))
        assertEquals("![a](a.jpg){w=60%}", removed("![a](a.jpg){rot=270 w=60%}", "rot"))
        assertEquals("![a](a.jpg){ w=60% }", removed("![a](a.jpg){ w=60%  rot=270 }", "rot"))
        assertEquals("![a](a.jpg)", removed("![a](a.jpg){rot=270}", "rot"))
        assertEquals("![a](a.jpg){#x}", removed("![a](a.jpg){#x rot=270}", "rot"))
        assertNull(noteePictureKeyRemoval("![a](a.jpg){w=60%}", 0, "rot"))
    }

    @Test
    fun theValuesAreWrittenAsTheReaderReadsThem() {
        assertEquals("60%", noteePictureWidthValue(0.6f))
        assertEquals("62.5%", noteePictureWidthValue(0.625f))
        assertEquals("10,5,80,90", noteePictureCropValue(NoteePictureCrop(0.1f, 0.05f, 0.8f, 0.9f)))
        assertEquals("33.3,0,66.7,100", noteePictureCropValue(NoteePictureCrop(1 / 3f, 0f, 2 / 3f, 1f)))
        val look = lookOf("![a](a.jpg){w=${noteePictureWidthValue(0.625f)} crop=${noteePictureCropValue(NoteePictureCrop(1 / 3f, 0f, 2 / 3f, 1f))}}")
        assertFalse(look.hasIgnoredKeys)
    }

    // ---- DECODING NEAR THE SIZE SHOWN ----

    @Test
    fun aPictureIsDecodedAtTheSizeItShowsAtOverItsCrop() {
        // At its own proportions, its width is enough
        assertEquals(400 to null, noteePictureDecodeSize(400, null, null, 0))
        assertEquals(800 to null, noteePictureDecodeSize(400, null, NoteePictureCrop(0f, 0f, 0.5f, 1f), 0))
        // A quarter turn: the width shown is the file's height
        assertEquals(null to 800, noteePictureDecodeSize(400, null, NoteePictureCrop(0f, 0f, 0.5f, 1f), 90))
        assertEquals(800 to null, noteePictureDecodeSize(400, null, NoteePictureCrop(0f, 0f, 0.5f, 1f), 180))
        // A tile fills both
        assertEquals(400 to 450, noteePictureDecodeSize(200, 450, NoteePictureCrop(0f, 0f, 0.5f, 1f), 0))
        assertEquals(450 to 400, noteePictureDecodeSize(200, 450, NoteePictureCrop(0f, 0f, 0.5f, 1f), 270))
        // Never a huge bitmap for a tiny crop
        assertEquals(4_096 to null, noteePictureDecodeSize(800, null, NoteePictureCrop(0f, 0f, 0.01f, 1f), 0))
    }

    // ---- THE CROP MODE'S VALUE ----

    // Whole percents of its edges: a frame against the right and the bottom edge never reads past
    // 100, which would make a crop that does not read
    @Test
    fun theCropModeWritesItsFrameInWholePercentsOfItsEdges() {
        assertEquals("10,5,80,90", noteePictureCropFrameValue(NoteePictureCrop(0.1f, 0.05f, 0.8f, 0.9f)))
        assertEquals("33,33,67,67", noteePictureCropFrameValue(NoteePictureCrop(0.3335f, 0.3335f, 0.6665f, 0.6665f)))
        assertNull(noteePictureCropFrameValue(NoteePictureCrop(0f, 0f, 1f, 1f)))
        assertNull(noteePictureCropFrameValue(NoteePictureCrop(0.002f, 0f, 0.998f, 1f)))
        val written = checkNotNull(noteePictureCropFrameValue(NoteePictureCrop(0.3335f, 0.3335f, 0.6665f, 0.6665f)))
        assertEquals(NoteePictureCrop(0.33f, 0.33f, 0.67f, 0.67f), lookOf("![a](a.jpg){crop=$written}").crop)
    }

    // ---- A GALLERY'S ORDER ----

    // Embeds on one line move whole with their {…}; w and align stay on the first
    @Test
    fun aGalleryOnOneLineIsReorderedAndItsSizeStaysFirst() {
        val line = "![a](a.jpg){w=50% align=center rot=90} ![b](b.jpg)"
        val spans = noteeEmbedSpansOf(line)!!.map { it.start to it.end }
        assertEquals("![b](b.jpg){w=50% align=center} ![a](a.jpg){rot=90}", line.withNoteeEdits(noteeGalleryOrderEdits(line, spans, 0, 1)!!))
        assertEquals("![b](b.jpg){w=50% align=center} ![a](a.jpg){rot=90}", line.withNoteeEdits(noteeGalleryOrderEdits(line, spans, 1, 0)!!))
        assertNull(noteeGalleryOrderEdits(line, spans, 1, 1))
    }

    // ---- THE ORIGINAL PROPORTIONS (ratio=original, 4.14) ----

    @Test
    fun ratioOriginalReadsInAnyCaseAndAnotherValueGetsTheDot() {
        assertEquals(NoteePictureLook(isOriginalRatio = true), lookOf("![a](a.jpg){ratio=original}"))
        assertEquals(NoteePictureLook(isOriginalRatio = true), lookOf("![a](a.jpg){Ratio=ORIGINAL}"))
        assertFalse(lookOf("![a](a.jpg){ratio=original}").isPlain, "a picture alone with it shows whole at its proportions")
        listOf("ratio=16:9", "ratio=", "ratio", "ratio=natural").forEach { group ->
            assertEquals(NoteePictureLook(hasIgnoredKeys = true), lookOf("![a](a.jpg){$group}"), group)
        }
        // A video always shows whole: the key is kept and ignored, with the dot
        assertTrue(noteeVideoLookOf("{ratio=original}").hasIgnoredKeys)
        assertFalse(noteeVideoLookOf("{ratio=original}").isOriginalRatio)
    }

    @Test
    fun ratioIsWrittenAndTakenOutAsOneKeyTheOthersKept() {
        val line = "![a](a.jpg){ rot=90  #x }"
        val written = line.withNoteeEdits(listOf(noteePictureKeyEdit(line, 0, NOTEE_PICTURE_RATIO, NOTEE_PICTURE_RATIO_ORIGINAL)!!))
        assertEquals("![a](a.jpg){ rot=90 ratio=original  #x }", written)
        assertEquals(line, written.withNoteeEdits(listOf(noteePictureKeyRemoval(written, 0, NOTEE_PICTURE_RATIO)!!)))
        assertEquals("![a](a.jpg)", "![a](a.jpg){ratio=original}".withNoteeEdits(listOf(noteePictureKeyRemoval("![a](a.jpg){ratio=original}", 0, NOTEE_PICTURE_RATIO)!!)))
    }

    // ratio is the gallery's, as w and align: it stays on whichever picture comes first
    @Test
    fun aGallerysRatioStaysOnItsFirstPictureWhenReordered() {
        val line = "![a](a.jpg){ratio=original rot=90} ![b](b.jpg)"
        val spans = noteeEmbedSpansOf(line)!!.map { it.start to it.end }
        assertEquals("![b](b.jpg){ratio=original} ![a](a.jpg){rot=90}", line.withNoteeEdits(noteeGalleryOrderEdits(line, spans, 0, 1)!!))
    }

    // ---- VIDEO PREVIEW FRAME (poster=...) ----

    @Test
    fun videoPosterReadsSecondsMillisAndClockFormatsAndIgnoresInvalid() {
        assertEquals(NoteePictureLook(posterMillis = 5_000L), noteeVideoLookOf("{poster=5s}"))
        assertEquals(NoteePictureLook(posterMillis = 12_500L), noteeVideoLookOf("{poster=12.5s}"))
        assertEquals(NoteePictureLook(posterMillis = 12_345L), noteeVideoLookOf("{poster=12.345s}"))
        assertEquals(NoteePictureLook(posterMillis = 12_500L), noteeVideoLookOf("{poster=12500ms}"))
        assertEquals(NoteePictureLook(posterMillis = 83_000L), noteeVideoLookOf("{poster=1:23}"))
        assertEquals(NoteePictureLook(posterMillis = 83_500L), noteeVideoLookOf("{poster=1:23.5}"))
        assertEquals(NoteePictureLook(posterMillis = 3_723_000L), noteeVideoLookOf("{poster=01:02:03}"))
        assertEquals(NoteePictureLook(posterMillis = 0L), noteeVideoLookOf("{poster=0s}"))
        assertFalse(noteeVideoLookOf("{poster=5s}").isPlain)
        assertFalse(noteeVideoLookOf("{poster=0s}").isPlain)

        listOf("poster=-5s", "poster=abc", "poster=1:75", "poster=", "poster").forEach { group ->
            assertEquals(NoteePictureLook(hasIgnoredKeys = true), noteeVideoLookOf("{$group}"), group)
        }
        // A still picture ignores poster= with the warning dot
        assertEquals(NoteePictureLook(hasIgnoredKeys = true), lookOf("![a](a.jpg){poster=5s}"))
    }

    @Test
    fun videoPosterValueFormatsAndWritesCleanly() {
        assertNull(noteeVideoPosterValue(0L))
        assertNull(noteeVideoPosterValue(-100L))
        assertEquals("5s", noteeVideoPosterValue(5_000L))
        assertEquals("12.5s", noteeVideoPosterValue(12_500L))
        assertEquals("12.34s", noteeVideoPosterValue(12_340L))
        assertEquals("12.345s", noteeVideoPosterValue(12_345L))

        val base = "![v](v.mp4){w=50% align=center}"
        val added = base.withNoteeEdits(listOf(noteePictureKeyEdit(base, 0, NOTEE_VIDEO_POSTER, "12.5s")!!))
        assertEquals("![v](v.mp4){w=50% align=center poster=12.5s}", added)
        val removed = added.withNoteeEdits(listOf(noteePictureKeyRemoval(added, 0, NOTEE_VIDEO_POSTER)!!))
        assertEquals(base, removed)
        val reset = added.withNoteeEdits(listOf(noteePictureReset(added, 0)!!))
        assertEquals("![v](v.mp4)", reset)
    }
}
