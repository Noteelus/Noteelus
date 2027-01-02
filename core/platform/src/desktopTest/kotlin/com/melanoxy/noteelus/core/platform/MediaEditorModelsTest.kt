package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.notee.NoteePictureCrop
import com.melanoxy.noteelus.core.notee.noteeEmbedReplacedEdit
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MediaEditorModelsTest {

    @Test
    fun imageEditSpecIdentityAndTransformsStayConsistent() {
        val id = ImageEditSpec()
        assertTrue(id.isIdentity)

        // Start with asymmetric crop in top-left corner: left=0.1, top=0.2, width=0.3, height=0.4
        val start = ImageEditSpec(crop = NoteePictureCrop(0.1f, 0.2f, 0.3f, 0.4f))
        assertFalse(start.isIdentity)

        // 4 CW rotations return to the original spec and crop
        val fourCw = start.rotatedClockwise().rotatedClockwise().rotatedClockwise().rotatedClockwise()
        assertEquals(0, fourCw.normalizedRotation)
        assertEquals(start.flipHorizontal, fourCw.flipHorizontal)
        assertEquals(start.flipVertical, fourCw.flipVertical)
        assertEquals(start.crop.left, fourCw.crop.left, 1e-4f)
        assertEquals(start.crop.top, fourCw.crop.top, 1e-4f)
        assertEquals(start.crop.width, fourCw.crop.width, 1e-4f)
        assertEquals(start.crop.height, fourCw.crop.height, 1e-4f)

        // CW then CCW returns to original
        val cwCcw = start.flippedHorizontally().rotatedClockwise().rotatedCounterClockwise().flippedHorizontally()
        assertEquals(0, cwCcw.normalizedRotation)
        assertFalse(cwCcw.flipHorizontal)
        assertFalse(cwCcw.flipVertical)
        assertEquals(start.crop.left, cwCcw.crop.left, 1e-4f)
        assertEquals(start.crop.top, cwCcw.crop.top, 1e-4f)

        // Flip horizontal then rotate CW swaps flip axis in display-canonical representation
        val flippedThenCw = start.flippedHorizontally().rotatedClockwise()
        assertEquals(90, flippedThenCw.normalizedRotation)
        assertFalse(flippedThenCw.flipHorizontal)
        assertTrue(flippedThenCw.flipVertical)
    }

    @Test
    fun imageEditSpecAspectRatioAndOutputDimensions() {
        val spec = ImageEditSpec().withAspectPreset(CropAspectPreset.Square, displayRatio = 2f)
        // On a 2:1 image (e.g. 2000x1000), a 1:1 square has normalized width = 0.5, height = 1.0, centered at left=0.25
        assertEquals(0.5f, spec.crop.width, 1e-4f)
        assertEquals(1.0f, spec.crop.height, 1e-4f)
        assertEquals(0.25f, spec.crop.left, 1e-4f)
        assertEquals(0.0f, spec.crop.top, 1e-4f)

        val (outW, outH) = spec.outputDimensions(2000, 1000)
        assertEquals(1000, outW)
        assertEquals(1000, outH)

        val rotated = spec.rotatedClockwise()
        assertEquals(1000 to 2000, rotated.displayDimensions(2000, 1000))
        assertEquals(1000 to 1000, rotated.outputDimensions(2000, 1000))
    }

    @Test
    fun exifOrientationReadsLittleAndBigEndianTags() {
        fun buildJpegWithOrientation(littleEndian: Boolean, orientation: Int): ByteArray {
            val tiff = ByteArray(28)
            if (littleEndian) {
                tiff[0] = 'I'.code.toByte(); tiff[1] = 'I'.code.toByte()
                tiff[2] = 42; tiff[3] = 0
                tiff[4] = 8; tiff[5] = 0; tiff[6] = 0; tiff[7] = 0
                tiff[8] = 1; tiff[9] = 0 // 1 IFD entry
                tiff[10] = 0x12; tiff[11] = 0x01 // Orientation tag 0x0112
                tiff[12] = 3; tiff[13] = 0 // SHORT
                tiff[14] = 1; tiff[15] = 0; tiff[16] = 0; tiff[17] = 0 // count = 1
                tiff[18] = orientation.toByte(); tiff[19] = 0
            } else {
                tiff[0] = 'M'.code.toByte(); tiff[1] = 'M'.code.toByte()
                tiff[2] = 0; tiff[3] = 42
                tiff[4] = 0; tiff[5] = 0; tiff[6] = 0; tiff[7] = 8
                tiff[8] = 0; tiff[9] = 1
                tiff[10] = 0x01; tiff[11] = 0x12
                tiff[12] = 0; tiff[13] = 3
                tiff[14] = 0; tiff[15] = 0; tiff[16] = 0; tiff[17] = 1
                tiff[18] = 0; tiff[19] = orientation.toByte()
            }
            val segLen = 2 + 6 + tiff.size
            return byteArrayOf(
                0xFF.toByte(), 0xD8.toByte(),
                0xFF.toByte(), 0xE1.toByte(),
                ((segLen shr 8) and 0xFF).toByte(), (segLen and 0xFF).toByte(),
                'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0,
            ) + tiff
        }

        for (o in 1..8) {
            assertEquals(o, readImageExifOrientation(buildJpegWithOrientation(true, o)))
            assertEquals(o, readImageExifOrientation(buildJpegWithOrientation(false, o)))
        }
        assertEquals(1, readImageExifOrientation(byteArrayOf(1, 2, 3, 4)))
        assertTrue(exifOrientationSwapsDimensions(6))
        assertFalse(exifOrientationSwapsDimensions(3))
    }

    @Test
    fun videoCutTimelineSplitCutTrimMergeAndPlaybackTarget() {
        val full = VideoCutTimeline.full(10_000L)
        assertTrue(full.isUnmodified())
        assertEquals(listOf(0L..10_000L), full.keptRanges())
        assertEquals(10_000L, full.totalKeptDurationMs())

        // Cannot split too close to boundary
        val (noSplit, noId) = full.splitAt(100L)
        assertNull(noId)
        assertEquals(1, noSplit.segments.size)

        // Split into 3 segments: [0..3000], [3000..7000], [7000..10000]
        val (t1, id2) = full.splitAt(3_000L)
        assertEquals(2L, id2)
        val (t2, id3) = t1.splitAt(7_000L)
        assertEquals(3L, id3)
        assertEquals(3, t2.segments.size)
        assertTrue(t2.isUnmodified()) // still all kept -> coalesced into [0..10000]

        // Cut middle passage
        val t3 = t2.toggleKept(id2!!)
        assertFalse(t3.isUnmodified())
        assertEquals(listOf(0L..3_000L, 7_000L..10_000L), t3.keptRanges())
        assertEquals(6_000L, t3.totalKeptDurationMs())

        // Playback skip behavior
        assertNull(t3.playbackTargetFor(1_000L)) // inside first kept segment
        assertEquals(7_000L, t3.playbackTargetFor(4_500L)) // inside middle cut segment -> skip to 7000
        assertNull(t3.playbackTargetFor(8_500L)) // inside final kept segment
        assertEquals(-1L, t3.playbackTargetFor(9_995L)) // end of last kept segment

        // Cannot cut the last remaining kept segment
        val cutFirst = t3.toggleKept(1L)
        assertEquals(listOf(7_000L..10_000L), cutFirst.keptRanges())
        val refused = cutFirst.toggleKept(id3!!)
        assertEquals(cutFirst, refused)

        // Move boundary clamps to MIN_VIDEO_SEGMENT_MS
        val moved = t3.moveBoundary(0, 100L)
        assertEquals(MIN_VIDEO_SEGMENT_MS, moved.segments[0].endMs)
        assertEquals(MIN_VIDEO_SEGMENT_MS, moved.segments[1].startMs)

        // Trim start and end
        val trimmed = full.trimStart(1_500L).trimEnd(8_500L)
        assertEquals(listOf(1_500L..8_500L), trimmed.keptRanges())
        assertEquals(7_000L, trimmed.totalKeptDurationMs())
        // Snap trim back to full
        val restored = trimmed.trimStart(100L).trimEnd(9_900L)
        assertTrue(restored.isUnmodified())

        // Merge boundary
        val merged = t3.mergeBoundary(0)
        assertEquals(2, merged.segments.size)
        assertEquals(listOf(0L..10_000L), merged.keptRanges())
    }

    @Test
    fun videoCutTimelineSplitAndSelectFramesInteriorPassage() {
        val trimmed = VideoCutTimeline.full(10_000L).trimStart(1_000L).trimEnd(9_000L)

        // Left-to-right: 1st split at 3s selects [3s..9s]; 2nd split at 5s frames and selects [3s..5s]
        val (t1, sel1) = trimmed.splitAndSelect(3_000L)
        assertNotNull(sel1)
        val seg1 = t1.segments.first { it.id == sel1 }
        assertEquals(3_000L..9_000L, seg1.startMs..seg1.endMs)

        val (t2, sel2) = t1.splitAndSelect(5_000L)
        assertNotNull(sel2)
        val seg2 = t2.segments.first { it.id == sel2 }
        assertEquals(3_000L..5_000L, seg2.startMs..seg2.endMs)
        assertEquals(listOf(1_000L..3_000L, 5_000L..9_000L), t2.toggleKept(sel2!!).keptRanges())

        // Right-to-left: 1st split at 5s selects [5s..9s]; 2nd split at 3s inside [1s..5s] selects [3s..5s]
        val (r1, rSel1) = trimmed.splitAndSelect(5_000L)
        assertNotNull(rSel1)
        val (r2, rSel2) = r1.splitAndSelect(3_000L)
        assertNotNull(rSel2)
        val rSeg2 = r2.segments.first { it.id == rSel2 }
        assertEquals(3_000L..5_000L, rSeg2.startMs..rSeg2.endMs)
        assertEquals(listOf(1_000L..3_000L, 5_000L..9_000L), r2.toggleKept(rSel2!!).keptRanges())

        // Second interior cut after an already-cut passage [3s..4s]
        val (afterCut, firstCutSel) = t2.splitAndSelect(4_000L) // splits [3s..5s] -> [3s..4s] & [4s..5s]
        val withCut = afterCut.toggleKept(firstCutSel!!)
        val (t3, s3) = withCut.splitAndSelect(6_000L) // [4s..6s]?, wait: cut [3s..4s], kept [4s..9s], cut [9s..10s] -> splits [4s..9s] into [4s..6s] + [6s..9s] -> selects [6s..9s]
        assertNotNull(s3)
        val (t4, s4) = t3.splitAndSelect(7_000L) // splits [6s..9s] (left=[4s..6s] kept, right=[9s..10s] cut) -> selects framed [6s..7s]
        assertNotNull(s4)
        val seg4 = t4.segments.first { it.id == s4 }
        assertEquals(6_000L..7_000L, seg4.startMs..seg4.endMs)
    }

    @Test
    fun videoCutTimelinePreviewRangesAndPositionMapping() {
        val t = VideoCutTimeline.full(40_000L)
            .splitAt(5_000L).first
            .splitAt(10_000L).first
            .let { tl -> tl.toggleKept(tl.segments[1].id) } // kept: [0..5s], cut: [5..10s], kept: [10..40s]

        // From 2s: [2s..5s] (3s) + [10s..37s] (27s) = 30s capped
        val from2s = t.previewRangesFrom(2_000L, maxDurationMs = 30_000L)
        assertEquals(listOf(2_000L..5_000L, 10_000L..37_000L), from2s)

        // From inside cut passage (7s): jumps to [10s..40s]
        val fromCut = t.previewRangesFrom(7_000L, maxDurationMs = 30_000L)
        assertEquals(listOf(10_000L..40_000L), fromCut)

        // Past end: wraps to first kept segment
        val fromEnd = t.previewRangesFrom(40_000L, maxDurationMs = 30_000L)
        assertEquals(listOf(0L..5_000L, 10_000L..35_000L), fromEnd)

        // Position mapping forward & inverse
        assertEquals(3_500L, mapPreviewPositionToSourceMs(from2s, 1_500L))
        assertEquals(11_000L, mapPreviewPositionToSourceMs(from2s, 4_000L))
        assertEquals(37_000L, mapPreviewPositionToSourceMs(from2s, 99_000L))
        assertEquals(1_500L, mapSourcePositionToPreviewMs(from2s, 3_500L))
        assertEquals(4_000L, mapSourcePositionToPreviewMs(from2s, 11_000L))
        assertEquals(null, mapSourcePositionToPreviewMs(from2s, 7_000L))
    }

    @Test
    fun noteeEmbedReplacedEditPreservesLayoutAndStripsStalePoster() {
        val line1 = "![Vacances](clip.mkv){w=70% align=center poster=12s}"
        val edit1 = noteeEmbedReplacedEdit(line1, 0, "cut-uuid.mp4", "Nouvelles vacances", stripPoster = true)
        assertNotNull(edit1)
        val result1 = line1.replaceRange(edit1.start, edit1.end, edit1.text)
        assertEquals("![Nouvelles vacances](cut-uuid.mp4){w=70% align=center}", result1)

        // When poster is the only attribute, removing it removes the entire {…} block
        val line2 = "![Film](movie.mkv){poster=5s}"
        val edit2 = noteeEmbedReplacedEdit(line2, 0, "movie-cut.mp4", null, stripPoster = true)
        assertNotNull(edit2)
        val result2 = line2.replaceRange(edit2.start, edit2.end, edit2.text)
        assertEquals("![Film](movie-cut.mp4)", result2)

        // Escapes brackets/backslashes in updated caption and leaves neighbor embeds untouched
        val line3 = "![A](one.png) ![B](two.mp4){w=50%}"
        val edit3 = noteeEmbedReplacedEdit(line3, 1, "two-cut.mp4", "Cut [v2]", stripPoster = true)
        assertNotNull(edit3)
        val result3 = line3.replaceRange(edit3.start, edit3.end, edit3.text)
        assertEquals("![A](one.png) ![Cut \\[v2\\]](two-cut.mp4){w=50%}", result3)
        val reparsed = readNoteeEmbeds(result3)
        assertEquals(2, reparsed?.size)
        assertEquals("Cut [v2]", reparsed?.get(1)?.alt)

        // Unchanged embed returns null
        assertNull(noteeEmbedReplacedEdit("![A](a.mp4){w=50%}", 0, "a.mp4", "A", stripPoster = true))

        // stripGeometry removes stale rot & crop while keeping width & align
        val line4 = "![photo](old.jpg){w=60% rot=90 crop=0.1,0.1,0.8,0.8 align=center}"
        val edit4 = noteeEmbedReplacedEdit(line4, 0, "new_edited.png", "photo", stripPoster = true, stripGeometry = true)
        assertNotNull(edit4)
        assertEquals("![photo](new_edited.png){w=60% align=center}", line4.replaceRange(edit4.start, edit4.end, edit4.text))
    }

    @Test
    fun videoAudioTrackDisplayLabelFormatsCleanly() {
        assertEquals(
            "ENG · Stereo AAC 2.0",
            VideoAudioTrack(0, language = "eng", title = "Stereo AAC 2.0", codec = "aac", channels = 2, isDefault = true).displayLabel("Piste")
        )
        assertEquals(
            "FRA · Commentaire · AAC 2.0",
            VideoAudioTrack(1, language = "fra", title = "Commentaire", codec = "aac", channels = 2).displayLabel("Piste")
        )
        assertEquals(
            "Piste 3 · AC3 5.1",
            VideoAudioTrack(2, language = "und", title = null, codec = "ac3", channels = 6).displayLabel("Piste")
        )
        assertEquals(
            "Track 1 · AAC 1.0",
            VideoAudioTrack(0, language = null, title = "", codec = "aac", channels = 1).displayLabel("Track")
        )
    }
}
