package com.melanoxy.noteelus.feature.editor.items.mediaEditor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.melanoxy.noteelus.core.platform.DesktopMediaEditorEngine
import com.melanoxy.noteelus.core.platform.MIN_VIDEO_EFFECT_MS
import com.melanoxy.noteelus.core.platform.MacAvVideoPlayer
import com.melanoxy.noteelus.core.platform.VideoEffectSpan
import com.melanoxy.noteelus.core.platform.VideoEffectTimeline
import com.melanoxy.noteelus.core.platform.VideoEffectType
import com.melanoxy.noteelus.core.platform.VideoExportClip
import com.melanoxy.noteelus.core.platform.buildVideoExportPlan
import com.melanoxy.noteelus.core.platform.evaluateVideoEffectProgress
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import com.melanoxy.noteelus.feature.editor.items.mediaEditor.computeDroppedEffectStartMs
import com.melanoxy.noteelus.feature.editor.items.mediaEditor.mapRootPointerToTimelineMs
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VideoEffectsModelAndExportTest {

    @Test
    fun smoothstepProgressEvaluatesEdgesRampsAndPlateau() {
        val span = VideoEffectSpan(
            id = 1L,
            type = VideoEffectType.ZOOM,
            startMs = 1_000L,
            endMs = 3_000L,
            intensity = 1.5f,
            transitionMs = 400L,
        )
        assertEquals(0f, evaluateVideoEffectProgress(span, 999L))
        assertEquals(0f, evaluateVideoEffectProgress(span, 1_000L))
        val midIn = evaluateVideoEffectProgress(span, 1_200L)
        assertTrue(abs(midIn - 0.5f) < 0.01f, "Expected smoothstep(0.5) == 0.5, got $midIn")
        assertEquals(1f, evaluateVideoEffectProgress(span, 2_000L))
        val midOut = evaluateVideoEffectProgress(span, 2_800L)
        assertTrue(abs(midOut - 0.5f) < 0.01f, "Expected smoothstep(0.5) == 0.5 on exit, got $midOut")
        assertEquals(0f, evaluateVideoEffectProgress(span, 3_001L))

        val instant = span.copy(transitionMs = 0L)
        assertEquals(1f, evaluateVideoEffectProgress(instant, 1_000L))
        assertEquals(1f, evaluateVideoEffectProgress(instant, 3_000L))
    }

    @Test
    fun effectTimelineSupportsAddMoveResizeRemoveWithoutSameTypeOverlap() {
        var tl = VideoEffectTimeline()
        val (afterZ1, z1Id) = tl.addEffect(VideoEffectType.ZOOM, atMs = 1_000L, totalDurationMs = 10_000L, defaultSpanMs = 2_000L)
        assertNotNull(z1Id)
        tl = afterZ1
        assertEquals(1_000L..3_000L, tl.effectById(z1Id)!!.let { it.startMs..it.endMs })

        // Adding another effect of a DIFFERENT type at the exact same timestamp is allowed
        val (afterBlur, b1Id) = tl.addEffect(VideoEffectType.BLUR, atMs = 1_000L, totalDurationMs = 10_000L, defaultSpanMs = 2_000L)
        assertNotNull(b1Id)
        tl = afterBlur

        // Adding a second ZOOM right next to the first avoids overlap
        val (afterZ2, z2Id) = tl.addEffect(VideoEffectType.ZOOM, atMs = 4_000L, totalDurationMs = 10_000L, defaultSpanMs = 2_000L)
        assertNotNull(z2Id)
        tl = afterZ2
        assertEquals(4_000L..6_000L, tl.effectById(z2Id)!!.let { it.startMs..it.endMs })

        // Moving z2 left clamps cleanly at z1.endMs (3_000L)
        tl = tl.moveEffect(z2Id, newStartMs = 2_000L, totalDurationMs = 10_000L)
        assertEquals(3_000L, tl.effectById(z2Id)!!.startMs)
        assertEquals(5_000L, tl.effectById(z2Id)!!.endMs)

        // Resizing z1 end past z2 start clamps cleanly at z2.startMs
        tl = tl.resizeEffectEnd(z1Id, newEndMs = 4_500L, totalDurationMs = 10_000L)
        assertEquals(3_000L, tl.effectById(z1Id)!!.endMs)

        // Resizing z2 start respects MIN_VIDEO_EFFECT_MS
        tl = tl.resizeEffectStart(z2Id, newStartMs = 4_900L)
        assertEquals(5_000L - MIN_VIDEO_EFFECT_MS, tl.effectById(z2Id)!!.startMs)

        // Remove works cleanly
        tl = tl.removeEffect(z1Id)
        assertNull(tl.effectById(z1Id))
        assertEquals(2, tl.effects.size)

        // TEXT effect add (with defaultText), update, non-overlap clamp, and resize
        val (afterT1, t1Id) = tl.addEffect(
            type = VideoEffectType.TEXT,
            atMs = 1_000L,
            totalDurationMs = 10_000L,
            defaultSpanMs = 2_000L,
            defaultText = "Bonjour",
        )
        assertNotNull(t1Id)
        tl = afterT1
        val t1 = tl.effectById(t1Id)!!
        assertEquals("Bonjour", t1.text)
        assertEquals(0xFFFFFFFF.toInt(), t1.textColorArgb)
        assertTrue(t1.textBackground)

        tl = tl.updateEffect(t1Id) {
            it.copy(text = "Café !", textColorArgb = 0xFFFACC15.toInt(), textBackground = false)
        }
        assertEquals("Café !", tl.effectById(t1Id)!!.text)
        assertEquals(0xFFFACC15.toInt(), tl.effectById(t1Id)!!.textColorArgb)
        assertEquals(false, tl.effectById(t1Id)!!.textBackground)

        val (afterT2, t2Id) = tl.addEffect(
            type = VideoEffectType.TEXT,
            atMs = 4_000L,
            totalDurationMs = 10_000L,
            defaultSpanMs = 2_000L,
            defaultText = "Suite",
        )
        assertNotNull(t2Id)
        tl = afterT2.moveEffect(t2Id, newStartMs = 2_000L, totalDurationMs = 10_000L)
        assertEquals(3_000L, tl.effectById(t2Id)!!.startMs)
        assertEquals(5_000L, tl.effectById(t2Id)!!.endMs)
    }

    @Test
    fun exportPlanProjectsVisualEffectsAcrossCutsAndSpeedChanges() {
        var tl = VideoEffectTimeline()
        // Speed 2x on 2s..4s (source 2s -> output 1s)
        tl = tl.copy(
            effects = listOf(
                VideoEffectSpan(id = 1L, type = VideoEffectType.SPEED, startMs = 2_000L, endMs = 4_000L, intensity = 2.0f, transitionMs = 0L),
                VideoEffectSpan(id = 2L, type = VideoEffectType.ZOOM, startMs = 1_000L, endMs = 4_000L, intensity = 1.5f, focusX = 0.25f, focusY = 0.75f, transitionMs = 300L),
                VideoEffectSpan(id = 3L, type = VideoEffectType.BLUR, startMs = 4_500L, endMs = 5_500L, intensity = 0.7f, transitionMs = 150L),
                VideoEffectSpan(id = 4L, type = VideoEffectType.TEXT, startMs = 1_500L, endMs = 3_500L, intensity = 1.0f, focusX = 0.5f, focusY = 0.8f, transitionMs = 180L, text = "Titre café"),
                VideoEffectSpan(id = 5L, type = VideoEffectType.TEXT, startMs = 4_500L, endMs = 5_500L, intensity = 1.0f, text = "   "),
            ),
            nextId = 6L,
        )
        // Kept range removes 4s..4.5s (only 0..4s and 4.5..6s kept)
        val plan = buildVideoExportPlan(
            keptRanges = listOf(0L..4_000L, 4_500L..6_000L),
            effects = tl,
        )
        assertEquals(3, plan.clips.size)
        assertEquals(VideoExportClip(0L, 2_000L, 1f), plan.clips[0])
        assertEquals(VideoExportClip(2_000L, 4_000L, 2f), plan.clips[1])
        assertEquals(VideoExportClip(4_500L, 6_000L, 1f), plan.clips[2])
        // Output duration: 2000 + 1000 + 1500 = 4500ms
        assertEquals(4_500L, plan.totalOutputDurationMs)
        assertTrue(plan.hasSpeedChanges)
        assertTrue(plan.hasVisualEffects)

        val zoom = plan.visualEffects.first { it.type == VideoEffectType.ZOOM }
        // Zoom covered source 1000..2000 (out 1000..2000) + source 2000..4000 at 2x (out 2000..3000) -> merged 1000..3000
        assertEquals(1_000L, zoom.startMs)
        assertEquals(3_000L, zoom.endMs)
        assertEquals(0.25f, zoom.focusX)
        assertEquals(0.75f, zoom.focusY)

        val blur = plan.visualEffects.first { it.type == VideoEffectType.BLUR }
        // Blur covered source 4500..5500 -> output starts right after 3000ms -> 3000..4000
        assertEquals(3_000L, blur.startMs)
        assertEquals(4_000L, blur.endMs)

        // Blank TEXT effect must be filtered out; non-blank TEXT projects across speed change:
        // source 1500..2000 (1x -> 1500..2000) + source 2000..3500 (2x -> 2000..2750) = 1500..2750
        val texts = plan.visualEffects.filter { it.type == VideoEffectType.TEXT }
        assertEquals(1, texts.size)
        assertEquals("Titre café", texts[0].text)
        assertEquals(1_500L, texts[0].startMs)
        assertEquals(2_750L, texts[0].endMs)

        // Only blank text -> plan.hasVisualEffects must be false
        val blankOnlyPlan = buildVideoExportPlan(
            keptRanges = listOf(0L..3_000L),
            effects = VideoEffectTimeline(
                effects = listOf(
                    VideoEffectSpan(id = 1L, type = VideoEffectType.TEXT, startMs = 0L, endMs = 2_000L, text = "   ")
                ),
                nextId = 2L,
            ),
        )
        assertEquals(false, blankOnlyPlan.hasVisualEffects)
    }

    @Test
    fun macOsExportsVideoWithZoomSpotlightBlurAndSpeed() = runBlocking {
        if (PlatformUtil.current != Platform.MacOS || !MacAvVideoPlayer.isAvailable) return@runBlocking
        val chargement = RepoPaths.composeResource("files/demo/chargement.mp4")
        if (!chargement.exists()) return@runBlocking

        val engine = DesktopMediaEditorEngine()
        assertTrue(engine.supportsVideoEffects)

        val tempDir = createTempDirectory("video-effects-mac-test").toFile()
        try {
            val effects = VideoEffectTimeline(
                effects = listOf(
                    VideoEffectSpan(id = 1L, type = VideoEffectType.ZOOM, startMs = 200L, endMs = 1_400L, intensity = 1.6f, focusX = 0.6f, focusY = 0.4f, transitionMs = 250L),
                    VideoEffectSpan(id = 2L, type = VideoEffectType.SPOTLIGHT, startMs = 800L, endMs = 1_800L, intensity = 0.65f, focusX = 0.5f, focusY = 0.5f, regionWidth = 0.4f, regionHeight = 0.35f, transitionMs = 200L),
                    VideoEffectSpan(id = 3L, type = VideoEffectType.BLUR, startMs = 300L, endMs = 1_100L, intensity = 0.8f, focusX = 0.25f, focusY = 0.25f, regionWidth = 0.25f, regionHeight = 0.2f, transitionMs = 120L),
                    VideoEffectSpan(id = 4L, type = VideoEffectType.SPEED, startMs = 1_000L, endMs = 2_200L, intensity = 2.0f, transitionMs = 0L),
                    VideoEffectSpan(id = 5L, type = VideoEffectType.TEXT, startMs = 200L, endMs = 1_600L, intensity = 1.0f, focusX = 0.5f, focusY = 0.82f, transitionMs = 180L, text = "Bonjour café !", textColorArgb = 0xFFFFFFFF.toInt(), textBackground = true),
                ),
                nextId = 6L,
            )
            val outFile = File(tempDir, "fx-out.mp4")
            val res = engine.exportVideoWithEffects(
                sourcePath = chargement.absolutePath,
                keptRanges = listOf(0L..2_600L),
                effects = effects,
                outputPath = outFile.absolutePath,
            )
            assertTrue(res.isSuccess, "macOS CoreImage effects export failed: ${res.exceptionOrNull()}")
            assertTrue(outFile.exists() && outFile.length() > 1000L)

            val poster = MacAvVideoPlayer().posterOf(outFile.absolutePath, 640, 400L)
            assertNotNull(poster, "Exported effects MP4 must decode in MacAvVideoPlayer")
            // Expected duration: 1000ms (1x) + 600ms (1200ms at 2x) + 400ms (1x) = 2000ms
            assertTrue(poster.durationMillis in 1_750L..2_300L, "Expected ~2000ms, got ${poster.durationMillis}")
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun ffmpegExportsVideoWithZoomSpotlightBlurAndSpeed() = runBlocking {
        val ffmpegExe = sequenceOf(
            System.getenv("NOTEELUS_FFMPEG"),
            "/opt/homebrew/bin/ffmpeg",
            "/usr/local/bin/ffmpeg",
            "/usr/bin/ffmpeg",
        ).filterNotNull().firstOrNull { File(it).canExecute() } ?: return@runBlocking

        val engine = DesktopMediaEditorEngine()
        val tempDir = createTempDirectory("video-effects-ffmpeg-test").toFile()
        try {
            // Use MKV so DesktopMediaEditorEngine runs the cross-platform FFmpeg effects path directly
            val srcMkv = File(tempDir, "src.mkv")
            val gen = ProcessBuilder(
                ffmpegExe, "-y", "-v", "error",
                "-f", "lavfi", "-i", "testsrc=duration=4.0:size=320x240:rate=24",
                "-f", "lavfi", "-i", "sine=frequency=440:duration=4.0",
                "-c:v", "libx264", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-ac", "2",
                srcMkv.absolutePath,
            ).redirectErrorStream(true).start()
            val genOut = gen.inputStream.bufferedReader().readText()
            assertEquals(0, gen.waitFor(), "Failed to generate test MKV: $genOut")

            val effects = VideoEffectTimeline(
                effects = listOf(
                    VideoEffectSpan(id = 1L, type = VideoEffectType.BLUR, startMs = 200L, endMs = 1_500L, intensity = 0.7f, focusX = 0.3f, focusY = 0.3f, regionWidth = 0.3f, regionHeight = 0.25f, transitionMs = 150L),
                    VideoEffectSpan(id = 2L, type = VideoEffectType.SPOTLIGHT, startMs = 1_000L, endMs = 2_400L, intensity = 0.6f, focusX = 0.5f, focusY = 0.5f, regionWidth = 0.4f, regionHeight = 0.35f, transitionMs = 200L),
                    VideoEffectSpan(id = 3L, type = VideoEffectType.ZOOM, startMs = 500L, endMs = 2_200L, intensity = 1.5f, focusX = 0.6f, focusY = 0.4f, transitionMs = 300L),
                    VideoEffectSpan(id = 4L, type = VideoEffectType.SPEED, startMs = 2_000L, endMs = 4_000L, intensity = 2.0f, transitionMs = 0L),
                    VideoEffectSpan(id = 5L, type = VideoEffectType.TEXT, startMs = 400L, endMs = 2_600L, intensity = 1.2f, focusX = 0.5f, focusY = 0.82f, transitionMs = 180L, text = "Bonjour café !", textColorArgb = 0xFFFACC15.toInt(), textBackground = false),
                ),
                nextId = 6L,
            )
            val outMp4 = File(tempDir, "fx-ffmpeg.mp4")
            val res = engine.exportVideoWithEffects(
                sourcePath = srcMkv.absolutePath,
                keptRanges = listOf(0L..4_000L),
                effects = effects,
                outputPath = outMp4.absolutePath,
            )
            assertTrue(res.isSuccess, "FFmpeg effects export failed: ${res.exceptionOrNull()}")
            assertTrue(outMp4.exists() && outMp4.length() > 1000L)

            val poster = engine.probeVideoPoster(outMp4.absolutePath, 320, 500L)
            assertNotNull(poster, "Exported FFmpeg MP4 must probe cleanly")
            // Expected duration: 2000ms (1x) + 1000ms (2000ms at 2x) = 3000ms
            assertTrue(poster.durationMillis in 2_700L..3_350L, "Expected ~3000ms, got ${poster.durationMillis}")
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun timelineDropMappingHandlesUnzoomedZoomedAndOutOfBoundsPointers() {
        val viewport = Rect(left = 100f, top = 400f, right = 616f, bottom = 520f)
        val padPx = 8f
        val trackW = 500f
        val durationMs = 10_000L

        // Unzoomed center & edges
        assertEquals(0L, mapRootPointerToTimelineMs(Offset(108f, 440f), viewport, padPx, trackW, 0f, durationMs))
        assertEquals(5_000L, mapRootPointerToTimelineMs(Offset(358f, 460f), viewport, padPx, trackW, 0f, durationMs))
        assertEquals(10_000L, mapRootPointerToTimelineMs(Offset(608f, 440f), viewport, padPx, trackW, 0f, durationMs))

        // Zoomed 2x (trackW = 1000f) scrolled by 250f -> viewport left+pad maps to 250/1000 = 2500ms
        assertEquals(2_500L, mapRootPointerToTimelineMs(Offset(108f, 460f), viewport, padPx, 1_000f, 250f, durationMs))
        assertEquals(5_000L, mapRootPointerToTimelineMs(Offset(358f, 460f), viewport, padPx, 1_000f, 250f, durationMs))

        // Outside vertical/horizontal bounds or invalid duration -> null
        assertNull(mapRootPointerToTimelineMs(Offset(358f, 380f), viewport, padPx, trackW, 0f, durationMs, verticalSlopPx = 16f))
        assertNull(mapRootPointerToTimelineMs(Offset(358f, 540f), viewport, padPx, trackW, 0f, durationMs, verticalSlopPx = 16f))
        assertNull(mapRootPointerToTimelineMs(Offset(80f, 460f), viewport, padPx, trackW, 0f, durationMs))
        assertNull(mapRootPointerToTimelineMs(Offset(640f, 460f), viewport, padPx, trackW, 0f, durationMs))
        assertNull(mapRootPointerToTimelineMs(Offset(358f, 460f), viewport, padPx, trackW, 0f, 0L))

        // Dropped effect centering & clamping
        assertEquals(3_750L, computeDroppedEffectStartMs(5_000L, durationMs = 10_000L, defaultSpanMs = 2_500L))
        assertEquals(0L, computeDroppedEffectStartMs(500L, durationMs = 10_000L, defaultSpanMs = 2_500L))
        assertEquals(7_500L, computeDroppedEffectStartMs(9_600L, durationMs = 10_000L, defaultSpanMs = 2_500L))
        assertEquals(0L, computeDroppedEffectStartMs(800L, durationMs = 1_500L, defaultSpanMs = 2_500L))
    }
}
