package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.AudioWaveform
import com.melanoxy.noteelus.core.platform.MacAvSoundPlayer
import com.melanoxy.noteelus.core.platform.MacAvVideoPlayer
import com.melanoxy.noteelus.core.platform.decodeAudioWaveform
import com.melanoxy.noteelus.core.platform.encodeAudioWaveform
import com.melanoxy.noteelus.core.platform.extractDesktopAudioWaveform
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.io.path.createTempDirectory
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MacAvSoundPlayerTest {

    private fun synthesizeSineWav(durationMillis: Int = 1_000, freqHz: Double = 440.0): ByteArray {
        val sampleRate = 16_000
        val totalSamples = (sampleRate * durationMillis) / 1_000
        val pcm = ByteArray(totalSamples * 2)
        val bb = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalSamples) {
            val env = 0.25 + 0.70 * (i.toDouble() / totalSamples.toDouble())
            val sample = (sin(2.0 * PI * freqHz * i / sampleRate) * 24_000.0 * env).roundToInt().toShort()
            bb.putShort(sample)
        }
        val format = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
        return ByteArrayOutputStream().also { out ->
            AudioSystem.write(
                AudioInputStream(ByteArrayInputStream(pcm), format, totalSamples.toLong()),
                AudioFileFormat.Type.WAVE,
                out,
            )
        }.toByteArray()
    }

    @Test
    fun waveformBinaryEncodingRoundTripsCleanly() {
        val peaks = FloatArray(160) { i -> (i / 159f).coerceIn(0f, 1f) }
        val rms = FloatArray(160) { i -> (peaks[i] * 0.6f).coerceIn(0f, peaks[i]) }
        val original = AudioWaveform(peaks = peaks, rms = rms, durationMillis = 222_345L)

        val encoded = encodeAudioWaveform(original)
        val decoded = decodeAudioWaveform(encoded)
        assertNotNull(decoded)
        assertEquals(original.durationMillis, decoded.durationMillis)
        assertEquals(original.peaks.size, decoded.peaks.size)
        for (i in peaks.indices) {
            assertTrue(kotlin.math.abs(original.peaks[i] - decoded.peaks[i]) <= 1f / 255f + 1e-4f)
            assertTrue(kotlin.math.abs(original.rms[i] - decoded.rms[i]) <= 1f / 255f + 1e-4f)
            assertTrue(decoded.rms[i] <= decoded.peaks[i] + 1e-5f)
        }
    }

    @Test
    fun desktopPcmWaveformExtractorComputesPeaksAndDuration() {
        val wavBytes = synthesizeSineWav(durationMillis = 1_000)
        val dir = createTempDirectory("waveform-pcm").toFile()
        try {
            val wavFile = File(dir, "tone.wav").apply { writeBytes(wavBytes) }
            val waveform = runBlocking { extractDesktopAudioWaveform(wavFile.absolutePath, buckets = 160) }
            assertNotNull(waveform)
            assertEquals(160, waveform.peaks.size)
            assertEquals(160, waveform.rms.size)
            assertTrue(waveform.durationMillis in 900..1_100, "unexpected duration ${waveform.durationMillis}")
            assertTrue(waveform.peaks.max() > 0.5f)
            assertTrue(waveform.rms.last() > waveform.rms.first(), "envelope ramp should rise")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun macAvSoundPlayerExtractsWaveformsAndStreamsAudioWhenAvailable() = runBlocking<Unit> {
        if (!MacAvVideoPlayer.isAvailable) return@runBlocking
        val player = MacAvSoundPlayer()
        listOf("a.mp3", "a.m4a", "a.aac", "a.wav", "a.flac", "a.aiff").forEach {
            assertTrue(player.playsItself(it), "expected playsItself($it)")
        }
        assertTrue(player.supportsStreaming)

        val dir = createTempDirectory("macav-sound").toFile()
        try {
            val wavFile = File(dir, "tone.wav").apply { writeBytes(synthesizeSineWav(durationMillis = 1_000)) }
            val wavWave = player.waveformOf(wavFile.absolutePath, buckets = 160)
            assertNotNull(wavWave)
            assertEquals(160, wavWave.peaks.size)
            assertTrue(wavWave.durationMillis in 900..1_100)
            assertTrue(wavWave.peaks.max() > 0.5f)

            val loaded = player.load(wavFile.absolutePath)
            try {
                assertFalse(loaded.isPlaying)
                assertTrue(loaded.durationMillis in 900..1_100)
                loaded.setVolume(0.5f)
                loaded.setMuted(true)
                loaded.seekTo(400L)
                loaded.setMuted(false)
            } finally {
                loaded.release()
            }

            // Real playback -> end -> seekTo(0L) + play() replay verification on a short muted WAV
            val shortWav = File(dir, "short.wav").apply { writeBytes(synthesizeSineWav(durationMillis = 250)) }
            val replayable = player.load(shortWav.absolutePath)
            try {
                replayable.setMuted(true)
                replayable.play()
                withTimeoutOrNull(3_000) {
                    delay(80)
                    while (replayable.isPlaying) delay(25)
                }
                assertFalse(replayable.isPlaying, "first playback should reach end cleanly")

                replayable.seekTo(0L)
                replayable.play()
                assertTrue(replayable.isPlaying, "replay after end must start playing again")
                withTimeoutOrNull(3_000) {
                    delay(80)
                    while (replayable.isPlaying) delay(25)
                }
                assertFalse(replayable.isPlaying, "second playback should also reach end cleanly")
            } finally {
                replayable.release()
            }

            // Convert to .m4a via macOS afconvert if available to verify AAC/M4A decode + waveform + stream
            val afconvert = File("/usr/bin/afconvert")
            if (afconvert.canExecute()) {
                val m4aFile = File(dir, "tone.m4a")
                val exit = ProcessBuilder(
                    afconvert.absolutePath,
                    "-f", "m4af",
                    "-d", "aac",
                    wavFile.absolutePath,
                    m4aFile.absolutePath,
                ).start().waitFor()
                if (exit == 0 && m4aFile.exists()) {
                    val m4aWave = player.waveformOf(m4aFile.absolutePath, buckets = 160)
                    assertNotNull(m4aWave)
                    assertEquals(160, m4aWave.peaks.size)
                    assertTrue(m4aWave.durationMillis in 850..1_200)
                    assertTrue(m4aWave.peaks.max() > 0.3f)

                    val m4aBytes = m4aFile.readBytes()
                    val source = object : RandomAccessByteSource {
                        override val size: Long = m4aBytes.size.toLong()
                        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                            if (position < 0 || position >= size) return -1
                            val avail = (size - position).toInt().coerceAtMost(length)
                            System.arraycopy(m4aBytes, position.toInt(), buffer, offset, avail)
                            return avail
                        }
                        override fun close() = Unit
                    }
                    val streamed = player.loadStream("tone.m4a", source)
                    try {
                        assertFalse(streamed.isPlaying)
                        assertTrue(streamed.durationMillis in 850..1_200)
                    } finally {
                        streamed.release()
                    }
                }
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
