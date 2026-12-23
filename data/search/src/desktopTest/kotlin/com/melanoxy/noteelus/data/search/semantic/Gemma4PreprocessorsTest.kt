package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.resolveDesktopBinary
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Gemma4PreprocessorsTest {

    @Test
    fun aspectRatioPreservingSizeIsDivisibleBy48AndPreservesAspect() {
        val maxPatches = 280 * 9 // 2520
        val (h, w) = Gemma4ImagePreprocessor.aspectRatioPreservingSize(
            height = 1080,
            width = 1920,
            maxPatches = maxPatches,
        )
        assertTrue(h > 0 && w > 0)
        assertEquals(0, h % 48)
        assertEquals(0, w % 48)
        assertTrue((h / 16) * (w / 16) <= maxPatches)
        assertTrue(w > h)
    }

    @Test
    fun imagePatchifyProducesRescaledValuesAndSentinelPaddingPositions() {
        val w = 48
        val h = 48
        val rgb = ByteArray(w * h * 3) { 255.toByte() }
        val maxSoft = 2
        val inputs = Gemma4ImagePreprocessor.preprocessRgbImages(
            images = listOf(DecodedRgbImage(w, h, rgb)),
            maxSoftTokens = maxSoft,
        )
        assertEquals(1, inputs.batchSize)
        assertEquals(maxSoft * 9, inputs.maxPatches)
        assertEquals(768, inputs.patchDim)
        assertEquals(listOf(1), inputs.softTokensPerImage)
        // First patch has RGB=1f
        assertEquals(1f, inputs.pixelValues[0], 1e-4f)
        // First 9 patches have non-negative (col, row), remainder are padded with -1
        assertEquals(0L, inputs.pixelPositionIds[0])
        assertEquals(0L, inputs.pixelPositionIds[1])
        assertEquals(1L, inputs.pixelPositionIds[2]) // second patch is (col=1, row=0)
        assertEquals(-1L, inputs.pixelPositionIds[9 * 2])
        assertEquals(-1L, inputs.pixelPositionIds[9 * 2 + 1])
    }

    @Test
    fun videoUniformSamplerRespectsMaxFrames() {
        val frames = List(20) { DecodedRgbImage(16, 16, ByteArray(16 * 16 * 3)) }
        val sampled = Gemma4ImagePreprocessor.sampleUniformFrames(frames, maxFrames = 8)
        assertEquals(8, sampled.size)
        assertTrue(sampled.first() === frames.first())
        assertTrue(sampled.last() === frames.last())
    }

    @Test
    fun audioFeatureExtractionComputesMagnitudeLogMelAndPaddingMask() {
        // 16000 samples (1 second at 16 kHz) -> right padded to multiple of 128 -> 16000 is already 125 * 128
        val samples = FloatArray(16_000) { n -> sin(2.0 * PI * 440.0 * n / 16_000.0).toFloat() * 0.5f }
        val out = Gemma4AudioPreprocessor.extractFeatures(samples)
        assertEquals(128, out.numFeatures)
        assertEquals(out.numFrames * 128, out.inputFeatures.size)
        assertEquals(out.numFrames, out.inputFeaturesMask.size)
        assertTrue(out.inputFeaturesMask.any { it })
        assertTrue(out.numSoftTokens > 0)
        assertTrue(out.inputFeatures.all { it.isFinite() })
    }

    @Test
    fun wavJavaSoundDecodeWorksInMemoryAndBlocksTempFileWhenDisallowed() {
        val wav = buildPcm16MonoWav(sampleRate = 16_000, numSamples = 1600)
        val decoded = assertNotNull(Gemma4AudioPreprocessor.decodeTo16kMono(wav, "wav", allowTempFile = false))
        assertEquals(1600, decoded.size)
        assertTrue(decoded.any { kotlin.math.abs(it) > 0.1f })

        // Unknown / empty or non-wav with allowTempFile=false when no ffmpeg decodable stream cleanly returns null
        assertNull(Gemma4AudioPreprocessor.decodeTo16kMono(byteArrayOf(1, 2, 3), "m4a", allowTempFile = false))

        // Direct sourceFile path decoding works for WAV as well (empty byteArray forces sourceFile path)
        val tmpWav = File.createTempFile("noteelus_test_src_", ".wav")
        try {
            tmpWav.writeBytes(wav)
            val fromFile = assertNotNull(
                Gemma4AudioPreprocessor.decodeTo16kMono(
                    audioBytes = ByteArray(0),
                    extension = "wav",
                    allowTempFile = false,
                    sourceFile = tmpWav,
                )
            )
            assertTrue(fromFile.size >= 1500)
        } finally {
            tmpWav.delete()
        }
    }

    @Test
    fun audioFeatureWindowsSplitLongAudioAndRespectMaxWindows() {
        // 75 seconds at 16 kHz = 1_200_000 samples -> 30s + 30s + 15s (3 windows)
        val totalSamples = 75 * Gemma4AudioPreprocessor.SAMPLING_RATE
        val waveform = FloatArray(totalSamples) { n -> sin(2.0 * PI * 440.0 * n / Gemma4AudioPreprocessor.SAMPLING_RATE).toFloat() * 0.4f }

        val windows = Gemma4AudioPreprocessor.extractFeatureWindows(waveform)
        assertEquals(3, windows.size)
        assertEquals(windows[0].numFrames, windows[1].numFrames)
        assertTrue(windows[2].numFrames < windows[0].numFrames)

        val capped = Gemma4AudioPreprocessor.extractFeatureWindows(waveform, maxWindows = 2)
        assertEquals(2, capped.size)
    }

    @Test
    fun randomAccessWavDecodesWithoutTempFileAndRespectsDurationCap() {
        val wav = buildPcm16MonoWav(sampleRate = 16_000, numSamples = 16_000 * 3) // 3s
        val source = object : RandomAccessByteSource {
            override val size: Long = wav.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (position < 0L || position >= size || length <= 0) return 0
                val p = position.toInt()
                val n = minOf(length, wav.size - p)
                wav.copyInto(buffer, offset, p, p + n)
                return n
            }
            override fun close() = Unit
        }
        val decoded = assertNotNull(
            Gemma4AudioPreprocessor.decodeTo16kMono(
                audioBytes = ByteArray(0),
                extension = "wav",
                allowTempFile = false,
                randomAccessSource = source,
                maxDurationSeconds = 1,
            )
        )
        assertEquals(16_000, decoded.size)
        assertTrue(decoded.any { kotlin.math.abs(it) > 0.1f })

        val ffmpeg = resolveDesktopBinary("ffmpeg")
        if (ffmpeg != null) {
            val mp3Out = File.createTempFile("noteelus_test_src_", ".mp3")
            val wavIn = File.createTempFile("noteelus_test_in_", ".wav")
            try {
                wavIn.writeBytes(wav)
                val p = ProcessBuilder(ffmpeg, "-y", "-hide_banner", "-loglevel", "error", "-i", wavIn.absolutePath, mp3Out.absolutePath)
                    .start()
                if (p.waitFor() == 0 && mp3Out.length() > 0L) {
                    val mp3Bytes = mp3Out.readBytes()
                    val mp3Source = object : RandomAccessByteSource {
                        override val size: Long = mp3Bytes.size.toLong()
                        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                            if (position < 0L || position >= size || length <= 0) return 0
                            val pos = position.toInt()
                            val n = minOf(length, mp3Bytes.size - pos)
                            mp3Bytes.copyInto(buffer, offset, pos, pos + n)
                            return n
                        }
                        override fun close() = Unit
                    }
                    val streamed = assertNotNull(
                        Gemma4AudioPreprocessor.decodeTo16kMono(
                            audioBytes = ByteArray(0),
                            extension = "mp3",
                            allowTempFile = false,
                            randomAccessSource = mp3Source,
                            maxDurationSeconds = 2,
                        )
                    )
                    assertTrue(streamed.size in 16_000..33_000, "Expected ~2s streamed samples, got ${streamed.size}")
                }
            } finally {
                mp3Out.delete()
                wavIn.delete()
            }
        }
    }

    private fun buildPcm16MonoWav(sampleRate: Int, numSamples: Int): ByteArray {
        val dataSize = numSamples * 2
        val baos = ByteArrayOutputStream(44 + dataSize)
        val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        hdr.put("RIFF".toByteArray())
        hdr.putInt(36 + dataSize)
        hdr.put("WAVE".toByteArray())
        hdr.put("fmt ".toByteArray())
        hdr.putInt(16)
        hdr.putShort(1) // PCM
        hdr.putShort(1) // mono
        hdr.putInt(sampleRate)
        hdr.putInt(sampleRate * 2)
        hdr.putShort(2)
        hdr.putShort(16)
        hdr.put("data".toByteArray())
        hdr.putInt(dataSize)
        baos.write(hdr.array())
        val pcm = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until numSamples) {
            val s = (sin(2.0 * PI * 440.0 * i / sampleRate) * 16_000).toInt().toShort()
            pcm.putShort(s)
        }
        baos.write(pcm.array())
        return baos.toByteArray()
    }
}
